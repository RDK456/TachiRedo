package app.tachiredo.sync

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.launch
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.manga.interactor.GetFavorites
import tachiyomi.domain.manga.model.Manga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.net.URLDecoder
import java.net.URLEncoder

/** A place in a title that can be handed to another device: the title, the chapter number and the page. */
data class ReadLink(val title: String, val chapter: Float, val page: Int) {
    fun text() = "tachiredo://read?t=" + URLEncoder.encode(title, "UTF-8").replace("+", "%20") + "&n=$chapter&p=$page"

    companion object {
        fun parse(text: String): ReadLink? {
            val trimmed = text.trim()
            if (!trimmed.startsWith("tachiredo://read?")) return null
            val parts = trimmed.substringAfter('?').split('&').associate { it.substringBefore('=') to it.substringAfter('=', "") }
            val title = runCatching { URLDecoder.decode(parts["t"].orEmpty(), "UTF-8") }.getOrNull()
                ?.takeIf { it.isNotBlank() } ?: return null
            return ReadLink(title, parts["n"]?.toFloatOrNull() ?: return null, parts["p"]?.toIntOrNull()?.coerceAtLeast(0) ?: 0)
        }

        fun share(context: Context, manga: Manga?, page: ReaderPage) {
            manga ?: return
            val link = ReadLink(manga.title, page.chapter.chapter.chapter_number, page.index).text()
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link)
            context.startActivity(Intent.createChooser(send, "Send this page"))
        }
    }
}

/** Opens a shared tachiredo://read link at its page, when the title is in this library. */
class ReadLinkActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val link = intent?.dataString?.let(ReadLink::parse) ?: return finish()
        lifecycleScope.launch {
            val found = withIOContext {
                val hidden = if (app.tachiredo.extras.Vault.unlocked.value) emptySet() else app.tachiredo.extras.Vault.ids.get()
                val manga = Injekt.get<GetFavorites>().await()
                    .firstOrNull { it.id.toString() !in hidden && it.title.equals(link.title, ignoreCase = true) }
                manga?.let { m ->
                    Injekt.get<GetChaptersByMangaId>().await(m.id)
                        .firstOrNull { it.chapterNumber.toFloat() == link.chapter }
                        ?.let { m.id to it.id }
                }
            }
            if (found == null) {
                toast("\"${link.title}\", chapter ${link.chapter}, is not in this library")
            } else {
                startActivity(ReaderActivity.newIntent(this@ReadLinkActivity, found.first, found.second, link.page))
            }
            finish()
        }
    }
}
