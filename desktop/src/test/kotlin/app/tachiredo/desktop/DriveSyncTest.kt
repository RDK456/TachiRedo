package app.tachiredo.desktop

import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DriveSyncTest {
    @Test
    fun `reads the newest file, writes it back and signs it as the PC`() {
        assumeTrue(Drive.hasKey)
        val dir = Files.createTempDirectory("drive").toFile()
        dir.resolve("google-token.txt").writeText("refresh")
        System.setProperty("tachiredo.drive", dir.path)
        val calls = mutableListOf<String>()
        var stored = "from the phone".toByteArray()
        var owner = ""
        val http = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        http.createContext("/") { ex ->
            val path = ex.requestURI.path
            val query = URLDecoder.decode(ex.requestURI.rawQuery.orEmpty(), "UTF-8")
            val body = ex.requestBody.readBytes()
            val method = ex.getRequestHeaders().getFirst("X-HTTP-Method-Override") ?: ex.requestMethod
            calls += "$method $path"
            val answer = when {
                path == "/token" -> """{"access_token":"t"}""".toByteArray()
                path == "/drive/v3/files" -> {
                    assertTrue("orderBy=modifiedTime desc" in query)
                    assertTrue("mimeType" !in query)
                    """{"files":[{"id":"newest"},{"id":"older"}]}""".toByteArray()
                }
                path == "/upload/drive/v3/files/newest" -> { stored = body; """{"id":"newest"}""".toByteArray() }
                path == "/drive/v3/files/newest" && method == "PATCH" -> { owner = String(body); "{}".toByteArray() }
                path == "/drive/v3/files/newest" -> stored
                else -> error("unexpected $method $path")
            }
            ex.sendResponseHeaders(200, answer.size.toLong())
            ex.responseBody.use { it.write(answer) }
        }
        http.start()
        val base = "http://127.0.0.1:${http.address.port}"
        val before = Drive.api to Drive.oauth
        try {
            Drive.api = base; Drive.oauth = base
            assertContentEquals("from the phone".toByteArray(), Drive.pull())
            Drive.push("from the pc".toByteArray())
            assertContentEquals("from the pc".toByteArray(), Drive.pull())
            assertEquals("""{"appProperties":{"deviceId":"tachiredo-pc"}}""", owner)
        } finally {
            Drive.api = before.first; Drive.oauth = before.second
            System.clearProperty("tachiredo.drive")
            http.stop(0)
            dir.deleteRecursively()
        }
    }
}
