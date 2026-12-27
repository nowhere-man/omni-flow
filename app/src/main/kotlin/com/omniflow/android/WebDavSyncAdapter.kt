package com.omniflow.android

import android.content.Context
import com.omniflow.core.data.sync.SyncAdapter
import com.omniflow.core.domain.model.BackupRecord
import com.omniflow.core.domain.model.RemoteBackupMeta
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlinx.datetime.Instant
import okhttp3.Credentials
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

internal object BackupCompression {
    fun compress(json: String): ByteArray {
        val bytes = ByteArrayOutputStream()
        GZIPOutputStream(bytes).bufferedWriter().use { it.write(json) }
        return bytes.toByteArray()
    }

    fun read(input: InputStream): String =
        GZIPInputStream(input).bufferedReader().use { it.readText() }
}

internal class WebDavHttpClient(
    private val client: OkHttpClient,
    private val credentials: () -> Pair<String, String>,
) {
    fun execute(
        url: String,
        method: String,
        headers: Map<String, String> = emptyMap(),
        body: RequestBody? = null,
    ): Response {
        val (username, password) = credentials()
        val request = Request.Builder().url(url).apply {
            if (username.isNotEmpty() || password.isNotEmpty()) {
                header("Authorization", Credentials.basic(username, password, Charsets.UTF_8))
            }
            headers.forEach { (name, value) -> header(name, value) }
        }.method(method, body).build()
        return client.newCall(request).execute()
    }

    fun ensureDirectory(url: String) {
        val normalized = if (url.endsWith('/')) url else "$url/"
        execute(normalized, "MKCOL").use { response ->
            when (response.code) {
                200, 201, 405 -> return
                409 -> {
                    if (directoryExists(normalized)) return
                    val parent = parentDirectoryUrl(normalized)
                        ?: error("WebDAV MKCOL 失败：409 ${response.body?.string().orEmpty().take(160)}")
                    ensureDirectory(parent)
                }
                else -> error("WebDAV MKCOL 失败：${response.code} ${response.body?.string().orEmpty().take(160)}")
            }
        }
        execute(normalized, "MKCOL").use { response ->
            if (response.code !in setOf(200, 201, 405) && !(response.code == 409 && directoryExists(normalized))) {
                error("WebDAV MKCOL 失败：${response.code} ${response.body?.string().orEmpty().take(160)}")
            }
        }
    }

    private fun directoryExists(url: String): Boolean =
        execute(url, "PROPFIND", headers = mapOf("Depth" to "0")).use { it.isSuccessful || it.code == 207 }

    private fun parentDirectoryUrl(url: String): String? {
        val parsed = url.toHttpUrlOrNull() ?: return null
        val segments = parsed.encodedPathSegments.filter(String::isNotEmpty)
        if (segments.size <= 1) return null
        val parentPath = segments.dropLast(1).joinToString(separator = "/", prefix = "/", postfix = "/")
        return parsed.newBuilder().encodedPath(parentPath).build().toString()
    }
}

class WebDavSyncAdapter internal constructor(
    private val httpClient: WebDavHttpClient,
    private val endpoint: () -> String,
    private val connectionId: () -> String,
) : SyncAdapter {
    constructor(context: Context) : this(
        httpClient = WebDavHttpClient(
            client = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .build(),
            credentials = { WebDavCredentials.username(context) to WebDavCredentials.password(context) },
        ),
        endpoint = { WebDavCredentials.endpoint(context) },
        connectionId = { WebDavCredentials.destinationId(context) },
    )

    override val destinationId: String get() = connectionId()

    override suspend fun listBackups(): Result<List<RemoteBackupMeta>> = networkResult {
        val directory = directoryUrl()
        fun listDirectory() = httpClient.execute(
            directory,
            "PROPFIND",
            headers = mapOf("Depth" to "1", "Content-Type" to "application/xml; charset=utf-8"),
            body = PROPFIND_BODY.toRequestBody(),
        )
        val first = listDirectory()
        val listing = if (first.code == 404 || first.code == 409) {
            first.close()
            httpClient.ensureDirectory(directory)
            listDirectory()
        } else first
        listing.use { connection ->
            requireStatus(connection, setOf(207))
            val response = connection.body?.string().orEmpty()
            val entries = HREF.findAll(response).toList()
            require(entries.isNotEmpty()) { "WebDAV 未返回有效的目录信息" }
            val base = directory.toHttpUrl()
            entries.mapNotNull { match ->
                val path = base.resolve(match.groupValues[1].trim()) ?: return@mapNotNull null
                parseMeta(path.pathSegments.last())
            }.distinctBy { it.backupId }
        }
    }

    override suspend fun uploadBackup(backup: BackupRecord): Result<Unit> = networkResult {
        val directory = directoryUrl()
        httpClient.ensureDirectory(directory)
        httpClient.execute(
            fileUrl(backup.meta, directory),
            "PUT",
            headers = mapOf("Content-Type" to "application/gzip"),
            body = BackupCompression.compress(backup.payload).toRequestBody(),
        ).use { requireStatus(it, setOf(200, 201, 204)) }
    }

    override suspend fun downloadBackup(meta: RemoteBackupMeta): Result<BackupRecord> = networkResult {
        httpClient.execute(fileUrl(meta), "GET").use { connection ->
            requireStatus(connection, setOf(200))
            val payload = BackupCompression.read(checkNotNull(connection.body).byteStream())
            BackupRecord(meta.deviceId, meta.backupId, meta.createdAt, payload)
        }
    }

    override suspend fun deleteBackup(meta: RemoteBackupMeta): Result<Unit> = networkResult {
        httpClient.execute(fileUrl(meta), "DELETE").use {
            requireStatus(it, setOf(200, 204, 404))
        }
    }

    private fun requireStatus(connection: Response, expected: Set<Int>) {
        if (connection.code in expected) return
        val detail = connection.body?.string().orEmpty()
        error("WebDAV ${connection.request.method} 失败：${connection.code} ${detail.take(160)}")
    }

    private fun directoryUrl(): String {
        val url = endpoint()
        require(url.isNotEmpty()) { "请先填写 WebDAV 服务器目录" }
        return "$url/omniflow/"
    }

    private fun fileUrl(meta: RemoteBackupMeta, directory: String = directoryUrl()): String {
        val name = "${meta.createdAt.toEpochMilliseconds()}_${meta.deviceId}_${meta.backupId}.backup"
        return directory.toHttpUrl().newBuilder().addPathSegment(name).build().toString()
    }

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
        private const val PROPFIND_BODY = """<?xml version="1.0"?><propfind xmlns="DAV:"><prop><getlastmodified/></prop></propfind>"""
        private val HREF = Regex("<[^>]*href[^>]*>(.*?)</[^>]*href>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

        suspend fun testConnection(endpoint: String, username: String, password: String): Result<Unit> = networkResult {
            val trimmedEndpoint = endpoint.trim()
            val trimmedUsername = username.trim()
            val trimmedPassword = password.trim()
            val client = WebDavHttpClient(
                client = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(10, TimeUnit.SECONDS).build(),
                credentials = { trimmedUsername to trimmedPassword },
            )
            val normalized = if (trimmedEndpoint.endsWith('/')) trimmedEndpoint else "$trimmedEndpoint/"
            client.execute(
                normalized,
                "PROPFIND",
                mapOf("Depth" to "0", "Content-Type" to "application/xml; charset=utf-8"),
                PROPFIND_BODY.toRequestBody(),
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

    private fun prefs(context: Context) = context.getSharedPreferences("webdav", Context.MODE_PRIVATE)
    fun endpoint(context: Context) = prefs(context).getString("endpoint", null).orEmpty()
    fun username(context: Context) = prefs(context).getString("username", null).orEmpty()
    fun destinationId(context: Context) = prefs(context).getString("destination_id", null).orEmpty()

    fun save(context: Context, endpoint: String, username: String, password: String) {
        val preferences = prefs(context)
        val directory = endpoint.trim().trimEnd('/')
        require(directory.startsWith("https://")) { "WebDAV 地址必须使用 HTTPS" }
        val user = username.trim()
        val sameDestination = preferences.getString("endpoint", null) == directory &&
            preferences.getString("username", null) == user
        val id = preferences.getString("destination_id", null)?.takeIf { sameDestination }
        val saved = preferences.edit()
            .putString("destination_id", id ?: UUID.randomUUID().toString())
            .putString("endpoint", directory)
            .putString("username", user)
            .putString("encrypted_password", cipher.encrypt(password.trim()))
            .commit()
        check(saved) { "保存 WebDAV 配置失败" }
    }

    fun password(context: Context): String {
        val preferences = prefs(context)
        return preferences.getString("encrypted_password", null)?.let(cipher::decrypt).orEmpty()
    }
}
