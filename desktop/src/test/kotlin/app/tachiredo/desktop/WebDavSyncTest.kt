package app.tachiredo.desktop

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class WebDavSyncTest {
    @Test
    fun `reads the phone's file and writes back only over what it read`() {
        var stored: ByteArray? = null
        var version = 1
        val http = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        http.createContext("/") { ex ->
            val body = ex.requestBody.readBytes()
            assertEquals("/dav/komikku/backup.proto", ex.requestURI.path)
            val tag = "\"$version\""
            var answer = ByteArray(0)
            val code = when {
                ex.requestMethod == "GET" && stored == null -> 404
                ex.requestMethod == "GET" -> { answer = stored!!; ex.responseHeaders.add("ETag", tag); 200 }
                ex.requestHeaders.getFirst("If-Match").let { it != null && it != tag } -> 412
                else -> { stored = body; version++; 201 }
            }
            ex.sendResponseHeaders(code, if (answer.isEmpty()) -1 else answer.size.toLong())
            ex.responseBody.use { it.write(answer) }
        }
        http.start()
        val keys = listOf("webdav_url", "webdav_folder", "webdav_user", "webdav_password", "sync_passphrase")
        val before = keys.associateWith { Options[it, if (it == "webdav_folder") "komikku" else ""] }
        try {
            Options.set("webdav_url", "http://127.0.0.1:${http.address.port}/dav/")
            Options.set("webdav_folder", "komikku")
            Options.set("webdav_user", "")
            Options.set("webdav_password", "")
            assertFailsWith<IllegalStateException> { WebDav.pull() }
            Options.set("webdav_user", "test")
            Options.set("webdav_password", "test")
            Options.set("sync_passphrase", "")
            assertNull(WebDav.pull())
            // a PC's title can start the file on an empty server
            val source = Sources.all.first().name
            val (first, changed) = writeBack(ByteArray(0), listOf(Entry(source = source, url = "/a", title = "From the PC", saved = true)), { 7L }, 1)
            assertEquals(1, changed)
            assertEquals(listOf("From the PC"), importBackup(first, emptyList()) { source }.first.map { it.title })
            stored = "from the phone".toByteArray()
            val (bytes, etag) = WebDav.pull()!!
            assertContentEquals("from the phone".toByteArray(), bytes)
            WebDav.push("from the pc".toByteArray(), etag)
            assertContentEquals("from the pc".toByteArray(), stored)
            assertFailsWith<IllegalStateException> { WebDav.push("stale".toByteArray(), etag) }
            assertContentEquals("from the pc".toByteArray(), stored)
        } finally {
            before.forEach { (k, v) -> Options.set(k, v) }
            http.stop(0)
        }
    }
}
