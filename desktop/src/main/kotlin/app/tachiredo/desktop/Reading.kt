package app.tachiredo.desktop

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.ViewDay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import java.io.File

enum class ReadingMode(val label: String, val icon: ImageVector) {
    WEBTOON("Vertical scroll", Icons.Rounded.ViewDay),
    LEFT_TO_RIGHT("Pages, left to right", Icons.Rounded.AutoStories),
    RIGHT_TO_LEFT("Pages, right to left", Icons.AutoMirrored.Rounded.MenuBook),
    ;

    fun next() = entries[(ordinal + 1) % entries.size]
}

/** How the reader shows a chapter; kept between runs in a small file. */
object Reading {
    private val file get() = File(Store.dataDir(), "reader.txt")
    private fun load(): List<String> = runCatching { file.readText().lines() }.getOrDefault(emptyList())

    private fun save() = runCatching {
        file.parentFile.mkdirs()
        file.writeText("${mode.name}\n$width\n$autoState")
    }

    private var modeState by mutableStateOf(load().getOrNull(0)?.let { n -> ReadingMode.entries.firstOrNull { it.name == n } } ?: ReadingMode.WEBTOON)
    private var widthState by mutableStateOf(load().getOrNull(1)?.toIntOrNull()?.coerceIn(400, 1600) ?: 800)

    private var autoState by mutableStateOf(load().getOrNull(2) == "true")

    /** Saves the first unread chapters of each library title when the Updates page finds them. */
    var autoDownload: Boolean
        get() = autoState
        set(value) { autoState = value; save() }

    /** Reading without leaving a trace in history or read marks. */
    var incognito by mutableStateOf(false)

    /** The open title. A mode picked while reading it stays with it. */
    var series by mutableStateOf<String?>(null)
    private var picked by mutableStateOf(0)

    var mode: ReadingMode
        get() {
            picked
            val own = series?.let { key -> Options["mode:$key", ""] }
            return ReadingMode.entries.firstOrNull { it.name == own } ?: modeState
        }
        set(value) {
            val key = series
            if (key != null) { Options.set("mode:$key", value.name); picked++ } else { modeState = value; save() }
        }
    var width: Int
        get() = widthState
        set(value) { widthState = value; save() }
}

/** Book mode: the pages facing each other where page [n] is. The cover stands alone, then pairs. */
internal fun spread(n: Int, count: Int): IntRange {
    if (n <= 0 || count <= 1) return 0..0
    val first = (n - 1) / 2 * 2 + 1
    return first..minOf(first + 1, count - 1)
}
