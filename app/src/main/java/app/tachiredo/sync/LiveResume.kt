package app.tachiredo.sync

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import eu.kanade.domain.sync.SyncPreferences
import eu.kanade.tachiyomi.data.sync.SyncDataJob
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.reader.ReaderViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tachiyomi.domain.chapter.interactor.GetChapter
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Picks up where another phone or the PC stopped: opening the reader fetches the newest page, leaving it uploads
 * this one, and when a different page arrives the reader asks which of the two to keep.
 */
class LiveResume(
    private val activity: ReaderActivity,
    private val viewModel: ReaderViewModel,
    private val goTo: (Int) -> Unit,
) {
    private val preferences: SyncPreferences = Injekt.get()
    private val getChapter: GetChapter = Injekt.get()
    private var leftAt: Pair<Long, Int>? = null

    fun start() {
        if (!preferences.isSyncEnabled()) return
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                SyncDataJob.startNow(activity)
                var seen: Pair<Long, Int>? = null
                var asked: Pair<Long, Int>? = null
                while (true) {
                    delay(2_000)
                    val chapter = viewModel.state.value.currentChapter?.chapter ?: continue
                    val id = chapter.id ?: continue
                    val saved = getChapter.await(id) ?: continue
                    val offer = id to saved.lastPageRead.toInt()
                    val differs = !saved.read && offer.second != chapter.last_page_read
                    // Seen twice in a row: a page this reader has just turned takes a moment to reach the database
                    if (differs && offer == seen && offer != asked) {
                        asked = offer
                        ask(chapter.last_page_read, offer.second)
                    }
                    seen = offer.takeIf { differs }
                }
            }
        }
    }

    private fun ask(here: Int, there: Int) {
        MaterialAlertDialogBuilder(activity)
            .setTitle("You read this on another device")
            .setMessage("This device: page ${here + 1}\nOther device: page ${there + 1}")
            .setPositiveButton("Go to page ${there + 1}") { _, _ -> goTo(there) }
            .setNegativeButton("Stay on page ${here + 1}", null)
            .show()
    }

    /** Called after history is written on leaving the reader. */
    fun left() {
        if (!preferences.isSyncEnabled()) return
        val chapter = viewModel.state.value.currentChapter?.chapter ?: return
        val now = (chapter.id ?: return) to chapter.last_page_read
        if (now == leftAt) return
        leftAt = now
        SyncDataJob.startNow(activity)
    }
}
