package app.tachiredo.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch

/** Status and score of a tracked title, sent to the tracker as they are picked. */
@Composable
internal fun TrackEdit(tracker: Tracker, id: Long, entry: Entry) {
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    fun send(status: ListStatus?, score: Int?) {
        message = "Saving…"
        scope.launch {
            message = runCatching { tracker.edit(id, status, score) }
                .fold({ "Saved" }, { "Failed: ${it.message}" })
            Log.add("Tracked", entry.title, "${tracker.name}: ${status?.label ?: "score $score"}, $message")
        }
    }
    Box {
        var menu by remember { mutableStateOf(false) }
        TextButton({ menu = true }) { Text("Status  ▾") }
        DropdownMenu(menu, { menu = false }) {
            ListStatus.entries.forEach { s -> DropdownMenuItem({ Text(s.label) }, { menu = false; send(s, null) }) }
        }
    }
    Box {
        var menu by remember { mutableStateOf(false) }
        TextButton({ menu = true }) { Text("Score  ▾") }
        DropdownMenu(menu, { menu = false }) {
            (10 downTo 1).forEach { n -> DropdownMenuItem({ Text("$n / 10") }, { menu = false; send(null, n) }) }
        }
    }
    message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
}
