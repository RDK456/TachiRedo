package app.tachiredo.source

import android.app.Application
import android.net.Uri
import android.text.InputType
import androidx.preference.EditTextPreference
import androidx.preference.PreferenceScreen
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.source.ConfigurableSource
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.SMangaUpdate
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.util.lang.compareToCaseInsensitiveNaturalOrder
import okhttp3.Credentials
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.ZipFile

/** The user's own OPDS library (Calibre, Komga, Kavita and the like). */
class OpdsSource : HttpSource(), ConfigurableSource {

    override val id: Long = kotatsuId("OPDS")
    override val name = "OPDS catalogue"
    override val lang = "all"
    override val supportsLatest = false
    override val baseUrl: String get() = getSourcePreferences().getString(URL, "").orEmpty().trim()

    override fun headersBuilder(): Headers.Builder = super.headersBuilder()

    /** Credentials go to the catalogue's own host only: a feed may link anywhere. */
    private fun request(url: String): Request {
        val builder = GET(url, headers).newBuilder()
        val user = getSourcePreferences().getString(USER, "").orEmpty()
        val host = Uri.parse(baseUrl).host
        if (user.isNotEmpty() && Uri.parse(url).host == host) {
            val password = getSourcePreferences().getString(PASSWORD, "").orEmpty()
            builder.header("Authorization", Credentials.basic(user, password, Charsets.UTF_8))
        }
        return builder.build()
    }

    private suspend fun feed(url: String): OpdsPage =
        client.newCall(request(url)).awaitSuccess().use { parseOpds(it.body.string(), it.request.url.toString()) }

    private fun OpdsEntry.toSManga() = SManga.create().also {
        // A folder is a series; a lone book is a series of one
        it.url = feed?.let { url -> "feed:$url" } ?: "book:$file"
        it.title = title
        it.thumbnail_url = cover
        it.author = author
        it.description = summary
    }

    private var nextPage: String? = null

    override suspend fun getPopularManga(page: Int): MangasPage {
        if (baseUrl.isEmpty()) throw IOException("Set the catalogue address in this source's settings")
        val url = if (page == 1) baseUrl else nextPage ?: return MangasPage(emptyList(), false)
        val result = feed(url)
        nextPage = result.next
        return MangasPage(result.entries.map { it.toSManga() }, result.next != null)
    }

    override suspend fun getLatestUpdates(page: Int) = getPopularManga(page)

    override suspend fun getSearchManga(page: Int, query: String, filters: FilterList): MangasPage {
        val all = getPopularManga(page)
        return MangasPage(all.mangas.filter { it.title.contains(query.trim(), true) }, all.hasNextPage)
    }

    override fun getFilterList() = FilterList()

    override suspend fun getMangaUpdate(
        manga: SManga,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SMangaUpdate {
        if (!fetchChapters) return SMangaUpdate(manga, chapters)
        val books = if (manga.url.startsWith("book:")) {
            listOf(manga.title to manga.url.removePrefix("book:"))
        } else {
            booksIn(manga.url.removePrefix("feed:"))
        }
        val list = books.mapIndexed { index, (title, url) ->
            SChapter.create().also {
                it.name = title
                it.url = url
                it.chapter_number = index + 1f
            }
        }
        return SMangaUpdate(manga.apply { initialized = true }, list.asReversed())
    }

    private suspend fun booksIn(start: String): List<Pair<String, String>> {
        val books = mutableListOf<Pair<String, String>>()
        var url: String? = start
        var pages = 0
        while (url != null && pages++ < MAX_FEED_PAGES) {
            val result = feed(url)
            result.entries.forEach { entry -> entry.file?.let { books += entry.title to it } }
            url = result.next
        }
        return books
    }

    override suspend fun getPageList(chapter: SChapter): List<Page> {
        val archive = download(chapter.url)
        val names = ZipFile(archive).use { zip ->
            zip.entries().asSequence()
                .filter { !it.isDirectory && it.name.substringAfterLast('.').lowercase() in IMAGES }
                .map { it.name }
                .sortedWith { a, b -> a.compareToCaseInsensitiveNaturalOrder(b) }
                .toList()
        }
        return names.mapIndexed { index, entry ->
            Page(index, url = "${chapter.url}\n$entry", imageUrl = "$PAGE_HOST${hash(chapter.url)}/$index")
        }
    }

    override suspend fun getImage(page: Page): Response {
        if (!page.imageUrl.orEmpty().startsWith(PAGE_HOST)) return super.getImage(page)
        val (bookUrl, entry) = page.url.split('\n', limit = 2)
        val archive = download(bookUrl)
        val bytes = ZipFile(archive).use { zip ->
            val found = zip.getEntry(entry) ?: throw IOException("Page missing from the book")
            zip.getInputStream(found).readBytes()
        }
        val type = entry.substringAfterLast('.').lowercase().replace("jpg", "jpeg")
        return Response.Builder()
            .request(Request.Builder().url(page.imageUrl!!).build())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(bytes.toResponseBody("image/$type".toMediaType()))
            .build()
    }

    private val downloadLock = kotlinx.coroutines.sync.Mutex()

    /** Whole books are fetched once and kept in the cache, which Android may clear. */
    private suspend fun download(url: String): File {
        downloadLock.lock()
        try {
            val directory = File(Injekt.get<Application>().cacheDir, "opds").apply { mkdirs() }
            val target = File(directory, hash(url) + ".cbz")
            if (target.length() > 0) return target
            val part = File(directory, target.name + ".part")
            client.newCall(request(url)).awaitSuccess().use { response ->
                response.body.byteStream().use { input -> part.outputStream().use(input::copyTo) }
            }
            if (!part.renameTo(target)) throw IOException("Cannot save the book")
            return target
        } finally {
            downloadLock.unlock()
        }
    }

    private fun hash(text: String) = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
        .take(12).joinToString("") { "%02x".format(it) }

    override fun getMangaUrl(manga: SManga) = manga.url.substringAfter(':')

    override fun getChapterUrl(chapter: SChapter) = chapter.url

    override suspend fun fetchRelatedMangaList(manga: SManga) = emptyList<SManga>()

    override val disableRelatedMangasBySearch = true

    override fun popularMangaRequest(page: Int) = throw UnsupportedOperationException()
    override fun popularMangaParse(response: Response) = throw UnsupportedOperationException()

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        fun field(key: String, label: String, secret: Boolean = false) {
            screen.addPreference(
                EditTextPreference(screen.context).apply {
                    this.key = key
                    title = label
                    if (secret) {
                        setOnBindEditTextListener {
                            it.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                        }
                    }
                },
            )
        }
        field(URL, "Catalogue address")
        field(USER, "User name")
        field(PASSWORD, "Password", secret = true)
    }

    private companion object {
        const val URL = "url"
        const val USER = "user"
        const val PASSWORD = "password"
        const val PAGE_HOST = "https://opds.tachiredo.invalid/"
        const val MAX_FEED_PAGES = 20
        val IMAGES = setOf("jpg", "jpeg", "png", "webp", "gif", "avif", "jxl")
    }
}
