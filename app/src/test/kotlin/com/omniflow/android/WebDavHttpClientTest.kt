package com.omniflow.android

import com.omniflow.core.domain.model.BackupRecord
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.Instant
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import java.io.IOException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer

class WebDavHttpClientTest {
    private lateinit var server: MockWebServer

    @BeforeTest
    fun setUp() {
        server = MockWebServer().apply { start() }
    }

    @AfterTest
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun connectionCheckReturnsHttpErrorsAndPropagatesCancellation() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(207))
        server.enqueue(MockResponse().setResponseCode(403))
        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(MockResponse().setResponseCode(429))
        val endpoint = server.url("/").toString()
        assertTrue(WebDavSyncAdapter.testConnection(endpoint, "", "").isSuccess)
        assertTrue(WebDavSyncAdapter.testConnection(endpoint, "", "").exceptionOrNull()?.message.orEmpty().contains("403"))
        assertTrue(WebDavSyncAdapter.testConnection(endpoint, "user", "bad").exceptionOrNull()?.message.orEmpty().contains("401"))
        assertTrue(WebDavSyncAdapter.testConnection(endpoint, "user", "bad").exceptionOrNull()?.message.orEmpty().contains("429"))
        assertFailsWith<CancellationException> { networkResult { throw CancellationException() } }
        Unit
    }

    @Test
    fun sanitizeWebDavInputRemovesInvisibleCharactersAndNbsp() = runBlocking {
        assertEquals("https://example.invalid/dav", sanitizeWebDavInput("\uFEFF\u00A0https://example.invalid/dav\u200B\u3000"))
        assertEquals("demo@example.invalid", sanitizeWebDavInput(" \u200Bdemo@example.invalid\n "))
        assertEquals("secret-pass", sanitizeWebDavInput("\u00A0secret\u200B-pass\r\n"))

        server.enqueue(MockResponse().setResponseCode(207))
        val endpoint = server.url("/dav").toString()
        assertTrue(
            WebDavSyncAdapter.testConnection("\u00A0$endpoint\u200B", " user\u200B ", "\uFEFFpass\u00A0").isSuccess,
        )
        val req = server.takeRequest()
        assertEquals(okhttp3.Credentials.basic("user", "pass", Charsets.UTF_8), req.getHeader("Authorization"))
    }

    @Test
    fun sendsCustomWebDavMethods() {
        val client = WebDavHttpClient(OkHttpClient(), credentials = { "" to "" })
        server.enqueue(MockResponse().setResponseCode(201))
        server.enqueue(MockResponse().setResponseCode(207))
        val url = server.url("/omniflow/").toString()

        client.execute(url, "MKCOL").use { assertEquals(201, it.code) }
        client.execute(
            url = url,
            method = "PROPFIND",
            headers = mapOf("Depth" to "1"),
            body = "<propfind xmlns=\"DAV:\" />".toRequestBody(),
        ).use { assertEquals(207, it.code) }

        assertEquals("MKCOL", server.takeRequest().method)
        val propfind = server.takeRequest()
        assertEquals("PROPFIND", propfind.method)
        assertEquals("1", propfind.getHeader("Depth"))
        assertEquals("<propfind xmlns=\"DAV:\" />", propfind.body.readUtf8())
    }

    @Test
    fun ensureDirectoryCreatesMissingParentsRecursively() {
        val client = WebDavHttpClient(OkHttpClient(), credentials = { "" to "" })
        server.enqueue(MockResponse().setResponseCode(409)) // MKCOL /dav/sub/omniflow/
        server.enqueue(MockResponse().setResponseCode(404)) // PROPFIND /dav/sub/omniflow/
        server.enqueue(MockResponse().setResponseCode(201)) // MKCOL /dav/sub/
        server.enqueue(MockResponse().setResponseCode(201)) // retry MKCOL /dav/sub/omniflow/

        client.ensureDirectory(server.url("/dav/sub/omniflow/").toString())

        val req1 = server.takeRequest()
        assertEquals("MKCOL", req1.method)
        assertEquals("/dav/sub/omniflow/", req1.path)
        val req2 = server.takeRequest()
        assertEquals("PROPFIND", req2.method)
        assertEquals("/dav/sub/omniflow/", req2.path)
        val req3 = server.takeRequest()
        assertEquals("MKCOL", req3.method)
        assertEquals("/dav/sub/", req3.path)
        val req4 = server.takeRequest()
        assertEquals("MKCOL", req4.method)
        assertEquals("/dav/sub/omniflow/", req4.path)
    }

    @Test
    fun ensureDirectoryAcceptsExistingDirectoryReturning409() {
        val client = WebDavHttpClient(OkHttpClient(), credentials = { "" to "" })
        server.enqueue(MockResponse().setResponseCode(409)) // MKCOL /dav/omniflow/
        server.enqueue(MockResponse().setResponseCode(207)) // PROPFIND /dav/omniflow/ -> exists

        client.ensureDirectory(server.url("/dav/omniflow/").toString())

        assertEquals("MKCOL", server.takeRequest().method)
        assertEquals("PROPFIND", server.takeRequest().method)
    }

    @Test
    fun compressedSnapshotRoundTripsAllProvidersAndRejectsTruncation() {
        val settings = AiSettings(
            enabled = true,
            activeProviderId = "second",
            providers = listOf(
                AiProviderProfile("first", "本地", "https://example.invalid/local", "", "model"),
                AiProviderProfile("second", "测试", "https://example.invalid/api", "synthetic-key", "model2"),
            ),
        )
        val json = Json.encodeToString(AiSettings.serializer(), settings)
        val bytes = BackupCompression.compress(json)
        val restored = BackupCompression.read(bytes.inputStream())
        assertEquals(settings, Json.decodeFromString(AiSettings.serializer(), restored))
        assertFailsWith<IOException> { BackupCompression.read(bytes.copyOf(bytes.size - 4).inputStream()) }
    }

    @Test
    fun missingDirectoryIsCreatedAndListedBeforeReportingEmptyHistory() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(MockResponse().setResponseCode(201))
        server.enqueue(MockResponse().setResponseCode(207).setBody(
            """<D:multistatus xmlns:D="DAV:"><D:response><D:href>/dav/omniflow/</D:href></D:response></D:multistatus>""",
        ))
        assertTrue(adapter().listBackups().getOrThrow().isEmpty())
        assertEquals(listOf("PROPFIND", "MKCOL", "PROPFIND"), List(3) { server.takeRequest().method })
    }

    private fun adapter() = WebDavSyncAdapter(
        WebDavHttpClient(OkHttpClient()) { "" to "" },
        endpoint = { server.url("/dav").toString() },
        connectionId = { "test" },
    )

    @Test
    fun uploadsListsAndRestoresCompressedSnapshotInOmniflowDirectory() = runBlocking {
        val adapter = adapter()
        val backup = BackupRecord("device", "id", Instant.fromEpochMilliseconds(42), """{"text":"测试"}""")
        val path = "/dav/omniflow/42_device_id.backup"
        server.enqueue(MockResponse().setResponseCode(201))
        server.enqueue(MockResponse().setResponseCode(201))
        adapter.uploadBackup(backup).getOrThrow()
        assertEquals("/dav/omniflow/", server.takeRequest().path)
        val put = server.takeRequest()
        assertEquals("PUT", put.method)
        assertEquals(path, put.path)
        assertEquals("application/gzip", put.getHeader("Content-Type"))
        server.enqueue(MockResponse().setResponseCode(207).setBody(
            """<D:multistatus xmlns:D="DAV:"><D:response><D:href>/dav/omniflow/</D:href></D:response>
                <D:response><D:href>$path</D:href></D:response></D:multistatus>""",
        ))
        val snapshot = adapter.listBackups().getOrThrow().single()
        assertEquals("PROPFIND", server.takeRequest().method)
        server.enqueue(MockResponse().setBody(put.body))
        assertEquals(backup, adapter.downloadBackup(snapshot).getOrThrow())
        assertEquals(path, server.takeRequest().path)
    }
}
