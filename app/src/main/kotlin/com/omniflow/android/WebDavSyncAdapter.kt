package com.omniflow.android

import android.content.Context
import android.net.Uri
import com.omniflow.core.data.sync.SyncAdapter
import com.omniflow.core.domain.model.BackupRecord
import com.omniflow.core.domain.model.RemoteBackupMeta
import java.util.concurrent.TimeUnit
import kotlinx.datetime.Instant
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

internal class WebDavHttpClient(
    private val client: OkHttpClient,
    private val credentials: () -> Pair<String, String>,
) {
    fun execute(
        url: String,
        method: String,
        headers: Map<String, String> = emptyMap(),
        body: String? = null,
    ): Response {
        val (username, password) = credentials()
        val request = Request.Builder().url(url).apply {
            if (username.isNotEmpty() || password.isNotEmpty()) {
                header("Authorization", Credentials.basic(username, password, Charsets.UTF_8))
            }
            headers.forEach { (name, value) -> header(name, value) }
        }.method(method, body?.toRequestBody()).build()
        return client.newCall(request).execute()
    }
}

class WebDavSyncAdapter(context: Context) : SyncAdapter {
    private val context = context.applicationContext
    private val preferences = this.context.getSharedPreferences("webdav", Context.MODE_PRIVATE)
    private val httpClient = WebDavHttpClient(
        client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build(),
        credentials = {
            preferences.getString("username", "").orEmpty() to WebDavCredentials.password(context)
        },
    )

    override suspend fun listBackups(): Result<List<RemoteBackupMeta>> = networkResult {
        ensureDirectory()
        open(
            directoryUrl(),
            "PROPFIND",
            headers = mapOf("Depth" to "1", "Content-Type" to "application/xml; charset=utf-8"),
            body = PROPFIND_BODY,
        ).use { connection ->
            requireStatus(connection, setOf(207))
            val response = connection.body?.string().orEmpty()
            HREF.findAll(response).mapNotNull { match ->
                val name = Uri.decode(match.groupValues[1]).substringAfterLast('/')
                parseMeta(name)
            }.distinctBy { it.backupId }.toList()
        }
    }

    override suspend fun uploadBackup(backup: BackupRecord): Result<Unit> = networkResult {
        ensureDirectory()
        val body = backup.payload
        open(
            fileUrl(fileName(backup.createdAt, backup.deviceId, backup.backupId)),
            "PUT",
            headers = mapOf("Content-Type" to "application/json; charset=utf-8"),
            body = body,
        ).use { requireStatus(it, setOf(200, 201, 204)) }
    }

    override suspend fun downloadBackup(meta: RemoteBackupMeta): Result<BackupRecord> = networkResult {
        open(fileUrl(fileName(meta.createdAt, meta.deviceId, meta.backupId)), "GET").use { connection ->
            requireStatus(connection, setOf(200))
            BackupRecord(meta.deviceId, meta.backupId, meta.createdAt, connection.body?.string().orEmpty())
        }
    }

    override suspend fun deleteBackup(meta: RemoteBackupMeta): Result<Unit> = networkResult {
        open(fileUrl(fileName(meta.createdAt, meta.deviceId, meta.backupId)), "DELETE").use {
            requireStatus(it, setOf(200, 204, 404))
        }
    }

    private fun ensureDirectory() {
        open(directoryUrl(), "MKCOL").use { requireStatus(it, setOf(201, 405)) }
    }

    private fun open(
        url: String,
        method: String,
        headers: Map<String, String> = emptyMap(),
        body: String? = null,
    ): Response = httpClient.execute(url, method, headers, body)

    private fun requireStatus(connection: Response, expected: Set<Int>) {
        if (connection.code in expected) return
        val detail = connection.body?.string().orEmpty()
        error("WebDAV ${connection.request.method} 失败：${connection.code} ${detail.take(160)}")
    }

    private fun endpoint(): String = preferences.getString("endpoint", "")
        ?.trim()
        ?.trimEnd('/')
        ?.takeIf(String::isNotEmpty)
        ?.also { require(it.startsWith("https://")) { "WebDAV 地址必须使用 HTTPS" } }
        ?: error("请先填写 WebDAV 服务器目录")

    private fun directoryUrl(): String = "${endpoint()}/backups/"
    private fun fileUrl(name: String): String = directoryUrl() + Uri.encode(name)
    private fun fileName(createdAt: Instant, deviceId: String, backupId: String) =
        "${createdAt.toEpochMilliseconds()}_${deviceId}_${backupId}.backup"

    private fun parseMeta(name: String): RemoteBackupMeta? {
        if (!name.endsWith(".backup")) return null
        val parts = name.removeSuffix(".backup").split('_', limit = 3)
        if (parts.size != 3) return null
        return RemoteBackupMeta(
            deviceId = parts[1],
            backupId = parts[2],
            createdAt = parts[0].toLongOrNull()?.let(Instant::fromEpochMilliseconds) ?: return null,
        )
    }

    companion object {
        const val PROPFIND_BODY = """<?xml version="1.0"?><propfind xmlns="DAV:"><prop><getlastmodified/></prop></propfind>"""
        val HREF = Regex("<[^>]*href[^>]*>(.*?)</[^>]*href>", RegexOption.IGNORE_CASE)

        suspend fun testConnection(endpoint: String, username: String, password: String): Result<Unit> = networkResult {
            val client = WebDavHttpClient(
                client = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(10, TimeUnit.SECONDS).build(),
                credentials = { username to password },
            )
            val normalized = if (endpoint.endsWith('/')) endpoint else "$endpoint/"
            client.execute(
                normalized,
                "PROPFIND",
                mapOf("Depth" to "0", "Content-Type" to "application/xml; charset=utf-8"),
                PROPFIND_BODY,
            ).use { response ->
                if (!response.isSuccessful && response.code != 207) {
                    error("服务器响应状态异常：HTTP ${response.code} ${response.message}")
                }
            }
        }
    }
}

object WebDavCredentials {
    private val cipher = CredentialCipher("omniflow-webdav")

    fun save(context: Context, endpoint: String, username: String, password: String) {
        context.getSharedPreferences("webdav", Context.MODE_PRIVATE).edit()
            .putString("endpoint", endpoint.trimEnd('/'))
            .putString("username", username)
            .putString("encrypted_password", cipher.encrypt(password))
            .remove("password")
            .apply()
    }

    fun password(context: Context): String {
        val preferences = context.getSharedPreferences("webdav", Context.MODE_PRIVATE)
        return preferences.getString("encrypted_password", null)?.let(cipher::decrypt).orEmpty()
    }
}
