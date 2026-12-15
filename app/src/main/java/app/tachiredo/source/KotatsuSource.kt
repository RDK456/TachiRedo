@file:OptIn(org.koitharu.kotatsu.parsers.InternalParsersApi::class)

package app.tachiredo.source

import android.net.Uri
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.PreferenceScreen
import androidx.preference.SwitchPreferenceCompat
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.source.ConfigurableSource
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.SMangaUpdate
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.jsoup.Jsoup
import org.koitharu.kotatsu.parsers.MangaParser
import org.koitharu.kotatsu.parsers.config.ConfigKey
import org.koitharu.kotatsu.parsers.model.ContentType
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaChapter
import org.koitharu.kotatsu.parsers.model.MangaListFilter
import org.koitharu.kotatsu.parsers.model.MangaListFilterOptions
import org.koitharu.kotatsu.parsers.model.MangaPage
import org.koitharu.kotatsu.parsers.model.MangaSource
import org.koitharu.kotatsu.parsers.model.MangaState
import org.koitharu.kotatsu.parsers.model.ParserMangaSource
import org.koitharu.kotatsu.parsers.model.SortOrder
import org.koitharu.kotatsu.parsers.model.YEAR_UNKNOWN
import org.koitharu.kotatsu.parsers.util.generateUid
import org.koitharu.kotatsu.parsers.util.toAbsoluteUrl
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** Stable id of a built-in source: must never change, the library is keyed on it. */
fun kotatsuId(name: String): Long {
    val bytes = MessageDigest.getInstance("MD5").digest("kotatsu/$name/1".toByteArray())
    return (0..7).map { bytes[it].toLong() and 0xff shl 8 * (7 - it) }.reduce(Long::or) and Long.MAX_VALUE
}

/** One Kotatsu parser presented as an ordinary source of this app. */
class KotatsuSource(private val source: ParserMangaSource) : HttpSource(), ConfigurableSource {

    override val id: Long = kotatsuId(source.name)
    override val name: String = source.title
    override val lang: String = source.locale.ifEmpty { "all" }
    override val supportsLatest = true
    val isAdult: Boolean get() = source.contentType == ContentType.HENTAI
    override val supportsRelatedMangas get() = true
    val isText: Boolean get() = source.contentType == ContentType.NOVEL || source.contentType == ContentType.BOOK

    private val parser: MangaParser by lazy { KotatsuContext.parser(source) }

    override val baseUrl: String get() = "https://${parser.domain}"

    override val client: OkHttpClient by lazy { KotatsuContext.clientFor(source) }

    override fun headersBuilder(): Headers.Builder = parser.getRequestHeaders().newBuilder()

    // region browsing

    /** Parsers page by item offset, the app by page number: remember where each page starts. */
    private val offsets = ConcurrentHashMap<Pair<Int, Int>, Int>()

    override suspend fun getPopularManga(page: Int) =
        list(page, pick(SortOrder.POPULARITY), MangaListFilter.EMPTY)

    override suspend fun getLatestUpdates(page: Int) =
        list(page, pick(SortOrder.UPDATED, SortOrder.NEWEST), MangaListFilter.EMPTY)

    override suspend fun getSearchManga(page: Int, query: String, filters: FilterList): MangasPage {
        val capabilities = parser.filterCapabilities
        val text = query.trim().takeIf { it.isNotEmpty() }
        if (text != null && !capabilities.isSearchSupported) return MangasPage(emptyList(), false)
        var filter = if (text == null || capabilities.isSearchWithFiltersSupported) {
            filters.toKotatsu()
        } else {
            MangaListFilter.EMPTY
        }
        if (text != null) filter = filter.copy(query = text)
        val chosen = filters.filterIsInstance<SortFilter>().firstOrNull()?.selected
        val order = when {
            text != null && SortOrder.RELEVANCE in parser.availableSortOrders -> SortOrder.RELEVANCE
            chosen != null -> chosen
            else -> pick(SortOrder.POPULARITY)
        }
        return list(page, order, filter)
    }

    /** Popular titles under the reader's favourite [genres], as far as this source has them; else just popular. */
    suspend fun suggest(genres: List<String>): List<SManga> {
        loadFilterOptions()
        val tags = filterOptions?.availableTags.orEmpty()
        val wanted = genres.mapNotNull { genre -> tags.firstOrNull { it.title.equals(genre, ignoreCase = true) } }
        // One tag at a time: asked for together, most sources only return titles carrying all of them
        val filters = wanted.take(if (parser.filterCapabilities.isMultipleTagsSupported) 3 else 1)
            .map { MangaListFilter(tags = setOf(it)) }
            .ifEmpty { listOf(MangaListFilter.EMPTY) }
        return filters.flatMap { list(1, pick(SortOrder.POPULARITY), it).mangas }.distinctBy { it.url }
    }

    private fun pick(vararg preferred: SortOrder): SortOrder =
        preferred.firstOrNull { it in parser.availableSortOrders } ?: parser.availableSortOrders.first()

    private suspend fun list(page: Int, order: SortOrder, filter: MangaListFilter): MangasPage {
        loadFilterOptions()
        val key = 31 * order.hashCode() + filter.hashCode()
        val offset = if (page == 1) 0 else offsets[key to page] ?: ((page - 1) * 20)
        val result = withMirrors { parser.getList(offset, order, filter) }
        offsets[key to page + 1] = offset + result.size
        return MangasPage(result.map { it.toSManga(it.url) }, result.isNotEmpty())
    }

    // endregion

    override suspend fun getMangaUpdate(
        manga: SManga,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SMangaUpdate {
        val details = withMirrors { parser.getDetails(manga.toKotatsu()) }
        return SMangaUpdate(
            // The url is the library's key, so keep the one the entry was added with
            if (fetchDetails) details.toSManga(manga.url).apply { initialized = true } else manga,
            // Parsers list oldest first, the app newest first
            if (fetchChapters) details.chapters.orEmpty().inMyLanguage().asReversed().map { it.toSChapter() } else chapters,
        )
    }

    /**
     * Multi-language sources name each translation's branch after its language. When one of them is the
     * user's, list only that; scanlation-group branches match no language and are all kept.
     */
    private fun List<MangaChapter>.inMyLanguage(): List<MangaChapter> {
        if (lang != "all" || !getSourcePreferences().getBoolean(MY_LANGUAGE, true)) return this
        val names = KotatsuContext.getPreferredLocales().flatMap {
            listOf(it.getDisplayLanguage(it), it.getDisplayLanguage(Locale.ENGLISH))
        }
        return filter { chapter -> names.any { chapter.branch?.startsWith(it, ignoreCase = true) == true } }
            .ifEmpty { this }
    }

    override suspend fun fetchRelatedMangaList(manga: SManga): List<SManga> =
        parser.getRelatedManga(manga.toKotatsu()).map { it.toSManga(it.url) }

    override suspend fun getPageList(chapter: SChapter): List<Page> {
        val pages = withMirrors { parser.getPages(chapter.toKotatsu()) }
        if (source.contentType == ContentType.NOVEL || source.contentType == ContentType.BOOK) {
            return textPages(pages.single())
        }
        return pages.mapIndexed { index, page -> Page(index, url = page.url) }
    }

    /** The chapter body comes as one `data:text/html;base64,` url. */
    private suspend fun textPages(page: MangaPage): List<Page> {
        val data = parser.getPageUrl(page)
        val payload = data.substringAfter(',')
        val html = if (data.substringBefore(',').endsWith("base64")) {
            KotatsuContext.decodeBase64(payload).decodeToString()
        } else {
            Uri.decode(payload)
        }
        return NovelPages.paginate(htmlToText(html)).mapIndexed { index, text ->
            // The text travels in the url; the image url only has to be unique for the page cache
            Page(index, url = text, imageUrl = "$TEXT_HOST${page.id}/$index")
        }
    }

    override suspend fun getImage(page: Page): Response {
        val imageUrl = page.imageUrl.orEmpty()
        return if (imageUrl.startsWith(TEXT_HOST)) {
            NovelPages.render(Request.Builder().url(imageUrl).build(), page.url)
        } else {
            super.getImage(page)
        }
    }

    override suspend fun getImageUrl(page: Page): String {
        val url = parser.getPageUrl(MangaPage(parser.generateUid(page.url), page.url, null, source))
        check(url.isNotEmpty()) { "Page url is empty" }
        return url
    }

    override fun imageRequest(page: Page): Request {
        var url = page.imageUrl!!
        if (getSourcePreferences().getBoolean(IMAGE_PROXY, false)) {
            url = "https://wsrv.nl/?we&url=" + Uri.encode(url)
        }
        return GET(url, headers).newBuilder()
            .tag(MangaSource::class.java, source)
            .build()
    }

    override fun getMangaUrl(manga: SManga): String = manga.toKotatsu().publicUrl

    override fun getChapterUrl(chapter: SChapter): String = chapter.url.toAbsoluteUrl(parser.domain)

    override fun popularMangaRequest(page: Int) = throw UnsupportedOperationException()
    override fun popularMangaParse(response: Response) = throw UnsupportedOperationException()

    /** On failure, try the source's other domains and keep the first one that answers. */
    private suspend fun <T : Any> withMirrors(block: suspend () -> T): T {
        return try {
            block()
        } catch (e: IOException) {
            val current = parser.domain
            val prefs = getSourcePreferences()
            val saved = prefs.getString(DOMAIN, null)
            for (mirror in parser.configKeyDomain.presetValues.filter { it != current }) {
                prefs.edit().putString(DOMAIN, mirror).commit()
                try {
                    return block()
                } catch (_: IOException) {
                    // next one
                }
            }
            prefs.edit().apply { if (saved == null) remove(DOMAIN) else putString(DOMAIN, saved) }.apply()
            throw e
        }
    }

    // region model mapping

    private fun Manga.toSManga(libraryUrl: String): SManga = SManga.create().also { out ->
        out.url = libraryUrl
        out.title = title
        out.thumbnail_url = largeCoverUrl ?: coverUrl
        out.author = authors.joinToString().ifEmpty { null }
        out.genre = tags.joinToString { it.title }.ifEmpty { null }
        out.description = description?.let(::htmlToText)
        out.status = when (state) {
            MangaState.ONGOING, MangaState.UPCOMING -> SManga.ONGOING
            MangaState.FINISHED -> SManga.COMPLETED
            MangaState.ABANDONED -> SManga.CANCELLED
            MangaState.PAUSED -> SManga.ON_HIATUS
            MangaState.RESTRICTED -> SManga.LICENSED
            null -> SManga.UNKNOWN
        }
        out.memo = buildJsonObject {
            put("id", JsonPrimitive(id))
            put("publicUrl", JsonPrimitive(publicUrl))
            // Other sites name the same title differently: kept so that a replacement can be found by any of them
            if (altTitles.isNotEmpty()) put("altTitles", JsonArray(altTitles.take(8).map { JsonPrimitive(it) }))
        }
    }

    private fun htmlToText(html: String): String {
        if ('<' !in html) return html.trim()
        val marked = html.replace(Regex("(?i)<br\\s*/?>|</p>"), "\n")
        return Jsoup.parseBodyFragment(marked).body().wholeText().replace(Regex("\n{3,}"), "\n\n").trim()
    }

    private fun SManga.toKotatsu() = Manga(
        id = memo.long("id") ?: parser.generateUid(url),
        title = originalTitle,
        altTitles = emptySet(),
        url = url,
        publicUrl = memo.string("publicUrl") ?: url.toAbsoluteUrl(parser.domain),
        rating = -1f,
        contentRating = null,
        coverUrl = originalThumbnailUrl,
        tags = emptySet(),
        state = null,
        authors = emptySet(),
        source = this@KotatsuSource.source,
    )

    private fun MangaChapter.toSChapter(): SChapter = SChapter.create().also { out ->
        out.url = url
        out.name = title?.takeIf { it.isNotBlank() } ?: listOfNotNull(
            volumeString()?.let { "Vol.$it" },
            numberString()?.let { "Chapter $it" },
        ).joinToString(" ").ifEmpty { "Chapter" }
        out.chapter_number = if (number > 0f) number else -1f
        out.date_upload = uploadDate
        out.scanlator = listOfNotNull(branch, scanlator).distinct().joinToString(" · ").ifEmpty { null }
        out.memo = buildJsonObject {
            put("id", JsonPrimitive(id))
            put("volume", JsonPrimitive(volume))
            branch?.let { put("branch", JsonPrimitive(it)) }
            scanlator?.let { put("scanlator", JsonPrimitive(it)) }
        }
    }

    private fun SChapter.toKotatsu() = MangaChapter(
        id = memo.long("id") ?: parser.generateUid(url),
        title = name,
        number = chapter_number.coerceAtLeast(0f),
        volume = memo.long("volume")?.toInt() ?: 0,
        url = url,
        scanlator = memo.string("scanlator"),
        uploadDate = date_upload,
        branch = memo.string("branch"),
        source = this@KotatsuSource.source,
    )

    private fun JsonObject.string(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.long(key: String) = string(key)?.toLongOrNull()

    // endregion

    // region filters

    @Volatile
    private var filterOptions: MangaListFilterOptions? = null

    private suspend fun loadFilterOptions() {
        if (filterOptions != null) return
        filterOptions = try {
            parser.getFilterOptions()
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            null // browsing must still work without filters
        }
    }

    private class SortFilter(private val orders: List<SortOrder>, initial: SortOrder) :
        Filter.Select<String>("Sort", orders.map { it.label() }.toTypedArray(), orders.indexOf(initial)) {
        val selected get() = orders[state]
    }

    private class Option<T>(label: String, val value: T) : Filter.CheckBox(label)
    private class TriOption<T>(label: String, val value: T) : Filter.TriState(label)
    private class Options<T>(label: String, val kind: String, items: List<Option<T>>) :
        Filter.Group<Option<T>>(label, items)
    private class TriOptions<T>(label: String, items: List<TriOption<T>>) : Filter.Group<TriOption<T>>(label, items)
    private class LocaleFilter(val locales: List<Locale>) : Filter.Select<String>(
        "Language",
        (listOf("Any") + locales.map { it.displayName }).toTypedArray(),
    )
    private class AuthorFilter : Filter.Text("Author")
    private class YearFilter(label: String, val kind: String) : Filter.Text(label)

    override fun getFilterList(): FilterList {
        val capabilities = parser.filterCapabilities
        val options = filterOptions
        val filters = mutableListOf<Filter<*>>()
        filters += SortFilter(parser.availableSortOrders.toList(), pick(SortOrder.POPULARITY))
        if (options == null) {
            filters += Filter.Header("Press Reset to load more filters")
            return FilterList(filters)
        }
        if (options.availableTags.isNotEmpty()) {
            val tags = options.availableTags.sortedBy { it.title }
            filters += if (capabilities.isTagsExclusionSupported) {
                TriOptions("Genres", tags.map { TriOption(it.title, it) })
            } else {
                Options("Genres", "tags", tags.map { Option(it.title, it) })
            }
        }
        fun <T : Enum<T>> group(label: String, kind: String, values: Set<T>) {
            if (values.isNotEmpty()) filters += Options(label, kind, values.map { Option(it.label(), it) })
        }
        group("Status", "states", options.availableStates)
        group("Content rating", "rating", options.availableContentRating)
        group("Type", "types", options.availableContentTypes)
        group("Demographic", "demographics", options.availableDemographics)
        if (options.availableLocales.isNotEmpty()) filters += LocaleFilter(options.availableLocales.toList())
        if (capabilities.isAuthorSearchSupported) filters += AuthorFilter()
        if (capabilities.isYearSupported) filters += YearFilter("Year", "year")
        if (capabilities.isYearRangeSupported) {
            filters += YearFilter("Year from", "from")
            filters += YearFilter("Year to", "to")
        }
        return FilterList(filters)
    }

    @Suppress("UNCHECKED_CAST")
    private fun FilterList.toKotatsu(): MangaListFilter {
        var out = MangaListFilter.EMPTY
        fun Options<*>.checked() = state.filter { it.state }.map { it.value as Any }.toSet()
        forEach { filter ->
            when (filter) {
                is Options<*> -> out = when (filter.kind) {
                    "tags" -> out.copy(tags = filter.checked() as Set<org.koitharu.kotatsu.parsers.model.MangaTag>)
                    "states" -> out.copy(states = filter.checked() as Set<MangaState>)
                    "rating" -> out.copy(
                        contentRating = filter.checked() as Set<org.koitharu.kotatsu.parsers.model.ContentRating>,
                    )
                    "types" -> out.copy(
                        types = filter.checked() as Set<ContentType>,
                    )
                    else -> out.copy(
                        demographics = filter.checked() as Set<org.koitharu.kotatsu.parsers.model.Demographic>,
                    )
                }
                is TriOptions<*> -> {
                    val items = filter.state as List<TriOption<org.koitharu.kotatsu.parsers.model.MangaTag>>
                    out = out.copy(
                        tags = items.filter { it.isIncluded() }.map { it.value }.toSet(),
                        tagsExclude = items.filter { it.isExcluded() }.map { it.value }.toSet(),
                    )
                }
                is LocaleFilter -> out = out.copy(locale = filter.locales.getOrNull(filter.state - 1))
                is AuthorFilter -> out = out.copy(author = filter.state.trim().ifEmpty { null })
                is YearFilter -> {
                    val year = filter.state.trim().toIntOrNull() ?: YEAR_UNKNOWN
                    out = when (filter.kind) {
                        "year" -> out.copy(year = year)
                        "from" -> out.copy(yearFrom = year)
                        else -> out.copy(yearTo = year)
                    }
                }
                else -> Unit
            }
        }
        // Parsers without multi-genre search reject more than one
        if (!parser.filterCapabilities.isMultipleTagsSupported) out = out.copy(tags = out.tags.take(1).toSet())
        return out
    }

    // endregion

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        val context = screen.context
        val keys = mutableListOf<ConfigKey<*>>().also { parser.onCreateConfig(it) }
        keys.forEach { key ->
            val preference = when (key) {
                is ConfigKey.Domain -> {
                    if (key.presetValues.size > 1) {
                        screen.addPreference(
                            ListPreference(context).apply {
                                this.key = key.key
                                title = "Mirror"
                                entries = arrayOf<CharSequence>(*key.presetValues)
                                entryValues = entries
                                setDefaultValue(key.defaultValue)
                                summary = "%s"
                            },
                        )
                    }
                    EditTextPreference(context).apply {
                        title = "Custom domain"
                        setDefaultValue(key.defaultValue)
                        summary = parser.domain
                    }
                }
                is ConfigKey.UserAgent -> EditTextPreference(context).apply {
                    title = "User-Agent"
                    setDefaultValue(key.defaultValue)
                }
                is ConfigKey.ShowSuspiciousContent -> SwitchPreferenceCompat(context).apply {
                    title = "Show suspicious content"
                    setDefaultValue(key.defaultValue)
                }
                is ConfigKey.SplitByTranslations -> SwitchPreferenceCompat(context).apply {
                    title = "Separate translations"
                    setDefaultValue(key.defaultValue)
                }
                is ConfigKey.InterceptCloudflare -> SwitchPreferenceCompat(context).apply {
                    title = "Bypass Cloudflare through WebView"
                    setDefaultValue(key.defaultValue)
                }
                is ConfigKey.PreferredImageServer -> ListPreference(context).apply {
                    title = "Image server"
                    entries = key.presetValues.values.map { it as CharSequence }.toTypedArray()
                    entryValues = key.presetValues.keys.map { (it ?: "") as CharSequence }.toTypedArray()
                    setDefaultValue(key.defaultValue ?: "")
                    summary = "%s"
                }
                is ConfigKey.DisableUpdateChecking -> null
            }
            if (preference != null) {
                preference.key = key.key
                screen.addPreference(preference)
            }
        }
        if (lang == "all") {
            screen.addPreference(
                SwitchPreferenceCompat(context).apply {
                    key = MY_LANGUAGE
                    title = "Only chapters in my language"
                    summary = "When the source has several translations"
                    setDefaultValue(true)
                },
            )
        }
        screen.addPreference(
            SwitchPreferenceCompat(context).apply {
                key = IMAGE_PROXY
                title = "Image proxy (wsrv.nl)"
                summary = "Load page images through a third-party proxy that recompresses them"
                setDefaultValue(false)
            },
        )
    }

    private companion object {
        const val TEXT_HOST = NovelPages.HOST
        const val DOMAIN = "domain"
        const val IMAGE_PROXY = "image_proxy"
        const val MY_LANGUAGE = "my_language_only"

        fun Enum<*>.label() = name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
}
