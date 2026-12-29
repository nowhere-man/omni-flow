package com.omniflow.android

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import android.content.Context
import com.omniflow.core.data.ai.OpenAiChatProtocol
import com.omniflow.core.domain.ai.CategorySuggester
import com.omniflow.core.domain.ai.CategorySuggestionRequest
import com.omniflow.core.domain.model.CategoryId
import com.omniflow.core.data.sync.AiSettingsBackup
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * 用 OpenAI 兼容接口给导入条目建议分类。
 *
 * 和 [WebDavSyncAdapter] 一个路子：core 只认接口，平台这边负责 HTTP 和密钥。
 * 请求体拼装和响应解析都在 core 的 [OpenAiChatProtocol] 里（那部分要能单测），
 * 这里只剩「把 body POST 出去」。
 */
class AiCategoryAdapter(context: Context) : CategorySuggester {
    private val credentials = (context.applicationContext as OmniFlowApplication).aiCredentials

    override suspend fun isConfigured(): Boolean = runCatching { credentials.settings.value.isUsable }.getOrDefault(false)

    override suspend fun suggest(request: CategorySuggestionRequest): Result<Map<String, CategoryId>> = networkResult {
        val settings = credentials.settings.value
        val provider = settings.activeProvider
        require(settings.enabled && provider != null && provider.isUsable) { "还没有配置 AI 服务" }
        buildMap {
            // 支出和收入的候选分类不同，分开问；每批最多 BATCH_SIZE 条，串行发避免触发限流
            request.entries.groupBy { it.type }.forEach { (type, typed) ->
                val options = request.optionsFor(type)
                if (options.isEmpty()) return@forEach
                typed.chunked(OpenAiChatProtocol.BATCH_SIZE).forEach { batch ->
                    val body = OpenAiChatProtocol.requestBody(provider.model, batch, options)
                    val content = OpenAiChatProtocol.parseContent(post(provider, body))
                    putAll(OpenAiChatProtocol.parseSuggestions(content, batch, options))
                }
            }
        }
    }

    /** 配置页的「测试连接」：一次最小请求就能同时验证地址、密钥和模型名。 */
    suspend fun testConnection(provider: AiProviderProfile): Result<String> = networkResult {
        require(provider.baseUrl.isNotBlank()) { "请先填写服务地址" }
        require(provider.model.isNotBlank()) { "请先填写模型名称" }
        val reply = OpenAiChatProtocol.parseContent(post(provider, OpenAiChatProtocol.pingBody(provider.model))).trim()
        if (reply.isEmpty()) "连接成功" else "连接成功：${reply.take(40)}"
    }

    private fun post(provider: AiProviderProfile, body: String): String {
        val connection = (URL(OpenAiChatProtocol.endpoint(provider.baseUrl)).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            // 大模型出字慢，读超时给到 60s；再长用户早就以为卡死了
            readTimeout = 60_000
            doInput = true
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            if (provider.apiKey.isNotEmpty()) setRequestProperty("Authorization", "Bearer ${provider.apiKey}")
        }
        try {
            connection.outputStream.use { it.write(body.encodeToByteArray()) }
            if (connection.responseCode !in 200..299) {
                val detail = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                error("AI 服务返回 ${connection.responseCode}：${detail.take(160)}")
            }
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}

@Serializable
data class AiProviderProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val baseUrl: String,
    val apiKey: String,
    val model: String,
) {
    /** 本地模型之类的服务不需要密钥，只要地址和模型名齐了就算可用。 */
    val isUsable: Boolean get() = baseUrl.isNotBlank() && model.isNotBlank()
}

@Serializable
data class AiSettings(
    val enabled: Boolean = false,
    val activeProviderId: String? = null,
    val providers: List<AiProviderProfile> = emptyList(),
) {
    val activeProvider: AiProviderProfile?
        get() = providers.firstOrNull { it.id == activeProviderId } ?: providers.firstOrNull()

    val isUsable: Boolean
        get() = enabled && activeProvider?.isUsable == true
}

/** 本机加密保存整个配置，备份导出原始 JSON，恢复时用当前设备的密钥重新加密。 */
internal class AiCredentials(
    private val read: () -> String,
    private val write: (String) -> Unit,
) : AiSettingsBackup {
    private val current by lazy { MutableStateFlow(Json.decodeFromString(AiSettings.serializer(), read())) }
    val settings get() = current.asStateFlow()

    @Synchronized
    override fun exportSettings(): String = read()

    suspend fun update(expected: AiSettings, transform: (AiSettings) -> AiSettings): Result<Unit> =
        withContext(Dispatchers.IO) {
            synchronized(this@AiCredentials) {
                if (expected != current.value) {
                    return@synchronized Result.failure(IllegalStateException("配置已变更，请重新编辑"))
                }
                val updated = transform(expected)
                try {
                    write(Json.encodeToString(AiSettings.serializer(), updated))
                    current.value = updated
                    Result.success(Unit)
                } catch (failure: Exception) {
                    Result.failure(IllegalStateException("保存 AI 配置失败", failure))
                }
            }
        }

    @Synchronized
    override fun restoreSettings(json: String) {
        val restored = try {
            Json.decodeFromString(AiSettings.serializer(), json)
        } catch (_: IllegalArgumentException) {
            error("备份中的 AI 配置无效")
        }
        write(json)
        current.value = restored
    }

    companion object {
        fun open(context: Context): AiCredentials {
            val prefs = context.getSharedPreferences("ai", Context.MODE_PRIVATE)
            val cipher = CredentialCipher("omniflow-ai")
            return AiCredentials(
                read = { prefs.getString("settings", null)?.let(cipher::decryptRequired) ?: "{}" },
                write = { json ->
                    val encrypted = if (json == "{}") null else cipher.encrypt(json)
                    val previous = prefs.getString("settings", null)
                    if (!prefs.edit().putString("settings", encrypted).commit()) {
                        // commit 失败时内存值也可能已更新，恢复后再允许导出备份。
                        prefs.edit().putString("settings", previous).apply()
                        error("保存 AI 配置失败")
                    }
                },
            )
        }
    }
}
