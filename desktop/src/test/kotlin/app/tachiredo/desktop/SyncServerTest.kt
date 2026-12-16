package app.tachiredo.desktop

import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.Base64
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SyncServerTest {
    @Test
    fun cryptoRefusesWhatItCannotOpen() {
        val sealed = SyncCrypto.seal("abc".toByteArray(), "pw")
        assertEquals("abc", String(SyncCrypto.open(sealed, "pw")))
        assertFailsWith<IllegalStateException> { SyncCrypto.open(sealed, "other") }
        assertFailsWith<IllegalStateException> { SyncCrypto.open(sealed, "") }
    }

    @Test
    fun servesOneFileToWhoeverKnowsThePassword() {
        val dir = createTempDirectory().toFile()
        val server = SyncServer(java.io.File(dir, "backup.proto"), "secret", outgoing = { it }, arrived = { check(String(it) != "bad") })
        server.start(0)
        val client = HttpClient.newHttpClient()
        fun ask(method: String, path: String, body: String? = null, password: String = "secret", match: String? = null): HttpResponse<String> {
            val b = HttpRequest.newBuilder(URI("http://127.0.0.1:${server.port}$path"))
                .header("Authorization", "Basic " + Base64.getEncoder().encodeToString("tachiredo:$password".toByteArray()))
                .method(method, body?.let { HttpRequest.BodyPublishers.ofString(it) } ?: HttpRequest.BodyPublishers.noBody())
            if (match != null) b.header("If-Match", match)
            return client.send(b.build(), HttpResponse.BodyHandlers.ofString())
        }
        try {
            assertEquals(401, ask("GET", "/backup.proto", password = "wrong").statusCode())
            assertEquals(404, ask("GET", "/backup.proto").statusCode())
            assertEquals(201, ask("PUT", "/backup.proto", "one").statusCode())
            val got = ask("GET", "/folder/backup.proto")
            assertEquals("one", got.body())
            val tag = got.headers().firstValue("ETag").get()
            assertEquals(201, ask("PUT", "/backup.proto", "two", match = tag).statusCode())
            assertEquals(412, ask("PUT", "/backup.proto", "three", match = tag).statusCode())
            assertEquals(500, ask("PUT", "/backup.proto", "bad").statusCode())
            assertEquals("two", ask("GET", "/backup.proto").body())
            assertEquals(404, ask("GET", "/../secrets.txt").statusCode())
            assertTrue(dir.listFiles()!!.all { it.name == "backup.proto" })
        } finally {
            server.stop()
            dir.deleteRecursively()
        }
    }
}
