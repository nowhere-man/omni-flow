package com.omniflow.android

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.omniflow.core.data.ai.OpenAiChatProtocol
import com.omniflow.core.domain.ai.CategorySuggester
import com.omniflow.core.domain.ai.CategorySuggestionRequest
import com.omniflow.core.domain.model.CategoryId
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * 用 OpenAI 兼容接口给导入条目建议分类。
 *
 * 和 [WebDavSyncAdapter] 一个路子：core 只认接口，平台这边负责 HTTP 和密钥。
 * 请求体拼装和响应解析都在 core 的 [OpenAiChatProtocol] 里（那部分要能单测），
 * 这里只剩「把 body POST 出去」。
 */
class AiCategoryAdapter(context: Context) : CategorySuggester {
    private val context = context.applicationContext

    override suspend fun isConfigured(): Boolean = AiCredentials.load(context).isUsable

    override suspend fun suggest(request: CategorySuggestionRequest): Result<Map<String, CategoryId>> = io {
        val settings = AiCredentials.load(context)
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
    suspend fun testConnection(provider: AiProviderProfile): Result<String> = io {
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

    private suspend fun <T> io(block: () -> T): Result<T> = withContext(Dispatchers.IO) {
        try {
            Result.success(block())
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            Result.failure(error)
        }
    }
}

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

/**
 * AI 配置的落盘。密钥必须走 Keystore 加密后再进 SharedPreferences——
 * 放 `AppPreferences` 会被 `SqlDelightBackupStore` 整表写进 WebDAV 备份的明文 JSON。
 */
object AiCredentials {
    private const val FILE = "ai"
    private const val ALIAS = "omniflow-ai"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    fun load(context: Context): AiSettings {
        val preferences = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val enabled = preferences.getBoolean("enabled", false)
        val activeProviderId = preferences.getString("active_provider_id", null)
        val rawProviders = preferences.getString("providers_json", null).orEmpty()
        val providers = parseProviders(rawProviders)
        val resolvedActiveId = providers.firstOrNull { it.id == activeProviderId }?.id
            ?: providers.firstOrNull()?.id
        return AiSettings(
            enabled = enabled,
            activeProviderId = resolvedActiveId,
            providers = providers,
        )
    }

    fun save(context: Context, settings: AiSettings) {
        val array = JSONArray()
        settings.providers.forEach { provider ->
            array.put(
                JSONObject()
                    .put("id", provider.id)
                    .put("name", provider.name.trim())
                    .put("base_url", provider.baseUrl.trim().trimEnd('/'))
                    .put("encrypted_api_key", encrypt(provider.apiKey))
                    .put("model", provider.model.trim()),
            )
        }
        val activeId = settings.providers.firstOrNull { it.id == settings.activeProviderId }?.id
            ?: settings.providers.firstOrNull()?.id
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putBoolean("enabled", settings.enabled)
            .putString("active_provider_id", activeId)
            .putString("providers_json", array.toString())
            .remove("base_url")
            .remove("model")
            .remove("encrypted_api_key")
            .apply()
    }

    private fun parseProviders(raw: String): List<AiProviderProfile> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val id = item.optString("id").ifBlank { UUID.randomUUID().toString() }
                    val name = item.optString("name")
                    val baseUrl = item.optString("base_url")
                    val apiKey = item.optString("encrypted_api_key").let(::decrypt)
                    val model = item.optString("model")
                    if (name.isNotBlank() || baseUrl.isNotBlank()) {
                        add(
                            AiProviderProfile(
                                id = id,
                                name = name,
                                baseUrl = baseUrl,
                                apiKey = apiKey,
                                model = model,
                            ),
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encrypt(value: String): String {
        if (value.isEmpty()) return ""
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        return "${Base64.encodeToString(cipher.iv, Base64.NO_WRAP)}:" +
            Base64.encodeToString(cipher.doFinal(value.encodeToByteArray()), Base64.NO_WRAP)
    }

    private fun decrypt(value: String): String = runCatching {
        if (value.isEmpty()) return@runCatching ""
        val (iv, payload) = value.split(':', limit = 2)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
        cipher.doFinal(Base64.decode(payload, Base64.NO_WRAP)).decodeToString()
    }.getOrDefault("")

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(
                    ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
        }.generateKey()
    }
}
