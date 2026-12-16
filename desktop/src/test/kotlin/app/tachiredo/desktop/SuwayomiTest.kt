package app.tachiredo.desktop

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.net.InetSocketAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** A stand-in server that answers the queries this app sends, to check they are read the way the real one writes them. */
class SuwayomiTest {
    private fun server(answer: (String, String?) -> String): Pair<HttpServer, String> {
        val http = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        http.createContext("/api/graphql") { ex ->
            val body = ex.requestBody.readBytes().decodeToString()
            val out = answer(body, ex.requestHeaders.getFirst("Authorization")).toByteArray()
            ex.sendResponseHeaders(200, out.size.toLong())
            ex.responseBody.use { it.write(out) }
        }
        http.start()
        return http to "http://127.0.0.1:${http.address.port}"
    }

    @Test
    fun `lists, details and pages are read from the server's answers`() = runBlocking {
        val (http, url) = server { q, _ ->
            when {
                "fetchSourceManga" in q -> """{"data":{"fetchSourceManga":{"mangas":[{"id":7,"sourceId":"99","url":"/m/solo","title":"Solo","thumbnailUrl":"/api/v1/manga/7/thumbnail"}]}}}"""
                "fetchManga(" in q -> """{"data":{"fetchManga":{"manga":{"id":7,"sourceId":"99","url":"/m/solo","title":"Solo","thumbnailUrl":"/api/v1/manga/7/thumbnail","realUrl":"https://x/7","author":"A","artist":null,"description":"d","genre":["Action"],"status":"ONGOING"}}}}"""
                "fetchChapters" in q -> """{"data":{"fetchChapters":{"chapters":[{"id":70,"url":"/c/1","name":"Ch 1","chapterNumber":1.0,"scanlator":null,"uploadDate":"1700000000000"}]}}}"""
                "fetchChapterPages" in q -> """{"data":{"fetchChapterPages":{"pages":["/api/v1/manga/7/chapter/1/page/0","/api/v1/manga/7/chapter/1/page/1"]}}}"""
                else -> """{"data":{}}"""
            }
        }
        try {
            Suwayomi.useTemporarily(url)
            val found = Suwayomi.list("sw:99", latest = false, query = "")
            assertEquals("$url/api/v1/manga/7/thumbnail", found.single().coverUrl)
            assertEquals("/m/solo", found.single().url)
            val manga = Suwayomi.details(Entry("sw:99", "/m/solo", "Solo"))
            assertEquals("Action", manga.tags.single().title)
            val chapter = manga.chapters!!.single()
            assertEquals(1700000000000, chapter.uploadDate)
            assertEquals("/c/1", chapter.url) // the extension's own address, so read marks match the phone's
            val pages = Suwayomi.pages(chapter)
            assertEquals(2, pages.size)
            assertTrue(pages[1].url.endsWith("/chapter/1/page/1"))
        } finally { http.stop(0) }
    }

    @Test
    fun `phone-only titles move onto the server's source with the same number`() {
        Suwayomi.sources.add(ServerSource(5, "X", "en", false, true))
        try {
            val moved = Suwayomi.adopt(listOf(Entry("${PHONE_ONLY}5", "/a", "A"), Entry("${PHONE_ONLY}6", "/b", "B")))
            assertEquals(listOf("sw:5", "${PHONE_ONLY}6"), moved.map { it.source })
            assertEquals("sw:5", Suwayomi.nameFor(5))
        } finally { Suwayomi.sources.removeAll { it.id == 5L } }
    }

    @Test
    fun `extensions for sources the library needs are found in the repository index`() = runBlocking {
        var base = ""
        val (http, url) = server { _, _ -> """{"data":{"settings":{"extensionRepos":["$base/index.min.json"]}}}""" }
        http.createContext("/index.min.json") { ex ->
            val out = """[{"pkg":"p.one","sources":[{"id":"11"},{"id":"12"}]},{"pkg":"p.two","sources":[{"id":"21"}]}]""".toByteArray()
            ex.sendResponseHeaders(200, out.size.toLong()); ex.responseBody.use { it.write(out) }
        }
        base = url
        try {
            Suwayomi.useTemporarily(url)
            Suwayomi.sources.add(ServerSource(21, "Two", "en", false, true))
            val library = listOf(
                Entry("${PHONE_ONLY}11", "/a", "A"), Entry("${PHONE_ONLY}12", "/b", "B"), // both from p.one
                Entry("${PHONE_ONLY}21", "/c", "C"), // p.two is installed already
                Entry("${PHONE_ONLY}99", "/d", "D"), // no repository carries it
                Entry("sw:11", "/e", "E"), // not phone-only
            )
            assertEquals(mapOf("p.one" to 2), Suwayomi.missingExtensions(library))
        } finally { Suwayomi.sources.removeAll { it.id == 21L }; http.stop(0) }
    }

    @Test
    fun `18+ sources and genres are hidden unless shown`() {
        Suwayomi.sources.add(ServerSource(31, "Lewd", "en", true, true))
        try {
            assertTrue(hiddenAsAdult("sw:31", emptyList(), show = false))
            assertTrue(hiddenAsAdult("sw:32", listOf("Action", " Hentai"), show = false))
            assertEquals(false, hiddenAsAdult("sw:32", listOf("Action"), show = false))
            assertEquals(false, hiddenAsAdult("sw:31", listOf("Hentai"), show = true))
        } finally { Suwayomi.sources.removeAll { it.id == 31L } }
    }

    @Test
    fun `the login goes on and a server error is reported`() = runBlocking {
        var seen: String? = null
        val (http, url) = server { q, auth ->
            seen = auth
            if ("boom" in q) """{"errors":[{"message":"No such thing"}]}""" else """{"data":{"sources":{"nodes":[{"id":1}]}}}"""
        }
        try {
            Suwayomi.useTemporarily(url, "me", "pw")
            Sources.httpClient.newBuilder().build() // the shared client carries the login interceptor
            assertEquals("Connected: 1 sources installed", Suwayomi.check())
            assertTrue(seen!!.startsWith("Basic "))
            Suwayomi.useTemporarily(url)
            val e = assertFailsWith<java.io.IOException> { Suwayomi.change("boom") }
            assertEquals("No such thing", e.message)
        } finally { http.stop(0) }
    }
}
