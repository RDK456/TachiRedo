package app.tachiredo.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.net.URLDecoder
import java.net.URLEncoder

/** The page another device left this chapter at, when it is not one this reader has been on. */
internal fun otherDevicePage(entry: Entry, chapterUrl: String, seen: Set<Int>, count: Int): Int? =
    entry.page.takeIf { entry.lastChapter == chapterUrl && it !in seen && it in 0 until count }

@Composable
internal fun OtherDeviceBar(entry: Entry, chapterUrl: String, at: Int, count: Int, goTo: (Int) -> Unit) {
    // Pages this reader has shown, and offers already turned down
    val seen = remember(chapterUrl) { mutableSetOf<Int>() }
    seen += at
    var dismissed by remember(chapterUrl) { mutableStateOf<Int?>(null) }
    val there = otherDevicePage(entry, chapterUrl, seen, count)
    LaunchedEffect(there) { if (there == null) dismissed = null }
    if (there == null || there == dismissed) return
    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.padding(12.dp)) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Another device is on page ${there + 1}")
            Button({ goTo(there) }) { Text("Go there") }
            TextButton({ dismissed = there }) { Text("Stay") }
        }
    }
}

/** A place in a title that can be handed to another device: the title, the chapter number and the page. */
internal data class ReadLink(val title: String, val chapter: Float, val page: Int) {
    fun text() = "tachiredo://read?t=" + URLEncoder.encode(title, "UTF-8").replace("+", "%20") + "&n=$chapter&p=$page"

    companion object {
        fun parse(text: String): ReadLink? {
            val query = text.trim().removePrefix("tachiredo://read?").takeIf { it != text.trim() } ?: return null
            val parts = query.split('&').associate { it.substringBefore('=') to it.substringAfter('=', "") }
            val title = runCatching { URLDecoder.decode(parts["t"].orEmpty(), "UTF-8") }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null
            return ReadLink(title, parts["n"]?.toFloatOrNull() ?: return null, parts["p"]?.toIntOrNull()?.coerceAtLeast(0) ?: 0)
        }
    }
}
