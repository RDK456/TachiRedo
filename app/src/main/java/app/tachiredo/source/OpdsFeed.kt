package app.tachiredo.source

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser

/** One entry of an OPDS (Atom) catalogue: either a folder ([feed]) or a downloadable book ([file]). */
data class OpdsEntry(
    val title: String,
    val summary: String?,
    val author: String?,
    val cover: String?,
    val feed: String?,
    val file: String?,
)

data class OpdsPage(val entries: List<OpdsEntry>, val next: String?)

/** Only archives of images can be read, so other book formats are not listed. */
fun parseOpds(xml: String, url: String): OpdsPage {
    val document = Jsoup.parse(xml, url, Parser.xmlParser())
    fun Element.links() = children().filter { it.tagName() == "link" }
    val feed = document.children().firstOrNull { it.tagName() == "feed" } ?: return OpdsPage(emptyList(), null)
    val entries = feed.children().filter { it.tagName() == "entry" }.mapNotNull { entry ->
        val links = entry.links()
        fun text(tag: String) = entry.children().firstOrNull { it.tagName() == tag }?.text()?.takeIf { it.isNotBlank() }
        val file = links.firstOrNull {
            val type = it.attr("type")
            "acquisition" in it.attr("rel") && ("zip" in type || "cbz" in type || "comicbook" in type)
        }?.absUrl("href")
        val folder = links.firstOrNull { "application/atom+xml" in it.attr("type") }?.absUrl("href")
        if (file == null && folder == null) return@mapNotNull null
        OpdsEntry(
            title = text("title") ?: return@mapNotNull null,
            summary = text("summary") ?: text("content"),
            author = entry.selectFirst("author > name")?.text(),
            cover = links.firstOrNull { it.attr("rel").endsWith("/image/thumbnail") }?.absUrl("href")
                ?: links.firstOrNull { "/image" in it.attr("rel") }?.absUrl("href"),
            feed = if (file == null) folder else null,
            file = file,
        )
    }
    return OpdsPage(entries, feed.links().firstOrNull { it.attr("rel") == "next" }?.absUrl("href"))
}
