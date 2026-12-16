package app.tachiredo.desktop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import org.koitharu.kotatsu.parsers.model.MangaListFilter
import org.koitharu.kotatsu.parsers.model.SortOrder

/** The new host when [finalUrl] is somewhere other than [domain], or null. */
internal fun movedTo(domain: String, finalUrl: String): String? {
    val host = finalUrl.toHttpUrlOrNull()?.host?.removePrefix("www.") ?: return null
    return host.takeIf { it != domain.removePrefix("www.") }
}

/** Sites change their address. When a source stops answering, this asks the old address where it went. */
internal object Heal {
    /** The new address when one was found and the source works there, otherwise null. */
    suspend fun tryHeal(name: String): String? = withContext(Dispatchers.IO) {
        val source = Sources.named(name) ?: return@withContext null
        val domain = runCatching { Sources.parser(source).domain }.getOrNull() ?: return@withContext null
        val final = runCatching {
            Sources.httpClient.newCall(Request.Builder().url("https://$domain/").header("User-Agent", Sources.getDefaultUserAgent()).build())
                .execute().use { it.request.url.toString() }
        }.getOrNull() ?: return@withContext null
        val moved = movedTo(domain, final) ?: return@withContext null
        val before = Options["domain:$name", ""]
        Options.set("domain:$name", moved)
        Sources.forget(name)
        // A parked domain answers too, so the move only counts when the source lists titles there
        val works = runCatching {
            val parser = Sources.parser(source)
            parser.getList(0, parser.availableSortOrders.firstOrNull() ?: SortOrder.POPULARITY, MangaListFilter.EMPTY).isNotEmpty()
        }.getOrDefault(false)
        if (!works) {
            Options.set("domain:$name", before)
            Sources.forget(name)
            return@withContext null
        }
        Log.add("Source fixed", source.title, "moved from $domain to $moved")
        moved
    }
}
