package app.tachiredo.desktop

import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Titles kept off Home, Library, History and Updates until the PIN is given.
 * shortcut: hides, does not encrypt; downloads and search still know the titles, encrypt if that is ever wanted.
 */
internal object Vault {
    var keys by mutableStateOf(Options["vault", ""].split('\n').filter { it.isNotEmpty() }.toSet())
        private set
    var unlocked by mutableStateOf(false)

    fun toggle(key: String) {
        keys = if (key in keys) keys - key else keys + key
        Options.set("vault", keys.joinToString("\n"))
    }

    fun visible(entries: List<Entry>, hidden: Set<String> = keys, open: Boolean = unlocked): List<Entry> =
        if (open || hidden.isEmpty()) entries else entries.filter { it.key !in hidden }
}

internal fun hashPin(pin: String, salt: String = java.util.UUID.randomUUID().toString()): String {
    val digest = java.security.MessageDigest.getInstance("SHA-256").digest((salt + pin).toByteArray())
    return salt + ":" + digest.joinToString("") { "%02x".format(it) }
}

internal fun pinMatches(pin: String, stored: String): Boolean =
    stored.contains(':') && hashPin(pin, stored.substringBefore(':')) == stored

private enum class Tool(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    GUIDE("How to use", androidx.compose.material.icons.Icons.AutoMirrored.Rounded.HelpOutline),
    TIME("I have a few minutes", androidx.compose.material.icons.Icons.Rounded.Timer), BINGE("Binge queue", androidx.compose.material.icons.Icons.AutoMirrored.Rounded.PlaylistPlay), CHARACTERS("Who is in this?", androidx.compose.material.icons.Icons.Rounded.People),
    ANIME("Where did the anime end?", androidx.compose.material.icons.Icons.Rounded.Movie), YEAR("My year in manga", androidx.compose.material.icons.Icons.Rounded.CalendarMonth), VAULT("Private vault", androidx.compose.material.icons.Icons.Rounded.Lock),
    SHRINK("Make downloads smaller", androidx.compose.material.icons.Icons.Rounded.Compress), DAYS("Time machine", androidx.compose.material.icons.Icons.Rounded.History), FIND("Find a page from a screenshot", androidx.compose.material.icons.Icons.Rounded.ImageSearch),
}

@Composable
internal fun ExtrasPage(store: Store, open: (Entry) -> Unit) {
    var tool by remember { mutableStateOf(Tool.GUIDE) }
    val library = Vault.visible(store.entries.filter { it.saved }).sortedBy { it.title.lowercase() }
    Row(Modifier.fillMaxSize().padding(24.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        Column(Modifier.width(240.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Extras", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(bottom = 8.dp))
            Tool.entries.forEach { FilterChip(tool == it, { tool = it }, { Text(it.label) }, leadingIcon = { androidx.compose.material3.Icon(it.icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary) }) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (tool) {
                Tool.GUIDE -> Guide()
                Tool.TIME -> {
                    Text("Titles you were in the middle of. A chapter is usually five to ten minutes; the last one you read comes first.")
                    Titles(library.filter { it.lastReadAt > 0 }.sortedByDescending { it.lastReadAt }, "Nothing started yet.", open)
                }
                Tool.BINGE -> Binge(library, open)
                Tool.CHARACTERS -> Ask("Title", Lookups::characters) { found ->
                    if (found.isEmpty()) Text("AniList has no characters for this title.")
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(found) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                it.image?.let { url -> Picture(url, "", Modifier.size(56.dp).clip(RoundedCornerShape(12.dp))) }
                                Column { Text(it.name); Text(it.role, style = MaterialTheme.typography.bodySmall) }
                            }
                        }
                    }
                }
                Tool.ANIME -> Ask("Title", Lookups::animeEnd) { Text(it) }
                Tool.YEAR -> {
                    val year = LocalDate.now().year
                    val since = ZonedDateTime.of(year, 1, 1, 0, 0, 0, 0, ZoneId.systemDefault()).toInstant()
                    val mine = library.filter { it.lastReadAt > 0 && Instant.ofEpochMilli(it.lastReadAt) >= since }
                    Text("$year", style = MaterialTheme.typography.displayMedium)
                    Text("${mine.size} titles read this year, ${mine.sumOf { it.read.size }} chapters finished in them", style = MaterialTheme.typography.titleLarge)
                    Titles(mine.sortedByDescending { it.read.size }.take(10), "Nothing read this year yet.", open) { "${it.read.size} chapters" }
                }
                Tool.VAULT -> VaultTool(store)
                Tool.SHRINK -> ShrinkTool()
                Tool.DAYS -> DaysTool(store)
                Tool.FIND -> FindPageTool(store)
            }
        }
    }
}

@Composable
private fun ShrinkTool() {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Text("Saves downloaded pages again as WebP, only where that makes them clearly smaller.")
    Button(enabled = !busy && Downloads.busy.isEmpty(), onClick = {
        busy = true
        status = "Working"
        scope.launch {
            val (pages, saved) = withContext(Dispatchers.IO) { Shrink.folder(java.io.File(Store.dataDir(), "downloads")) }
            status = "$pages pages made smaller, ${saved / 1_048_576} MB freed"
            busy = false
        }
    }) { Text("Start") }
    if (status.isNotEmpty()) Text(status)
}

@Composable
private fun DaysTool(store: Store) {
    var picked by remember { mutableStateOf<java.io.File?>(null) }
    var status by remember { mutableStateOf("") }
    val days = remember(status) { TimeMachine.days() }
    Text("Your library on each of the last days you opened the app.")
    if (status.isNotEmpty()) Text(status)
    if (days.isEmpty()) Text("No saved days yet. One is kept every day from now on.")
    LazyColumn {
        items(days, key = { it.name }) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { picked = it }.padding(12.dp)) { Text(it.nameWithoutExtension) }
        }
    }
    picked?.let { day ->
        AlertDialog(
            onDismissRequest = { picked = null },
            title = { Text("Go back to ${day.nameWithoutExtension}?") },
            text = { Text("Titles, read marks and history on this PC become what they were that day. How they are now is kept beside the days as before-restore.json.") },
            confirmButton = {
                TextButton({
                    status = runCatching {
                        val then = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }.decodeFromString(kotlinx.serialization.builtins.ListSerializer(Entry.serializer()), day.readText())
                        java.io.File(Store.dataDir(), "before-restore.json").writeText(kotlinx.serialization.json.Json.encodeToString(kotlinx.serialization.builtins.ListSerializer(Entry.serializer()), store.entries))
                        store.replace(then)
                        "Back to ${day.nameWithoutExtension}"
                    }.getOrElse { "That day could not be read: ${it.message}" }
                    picked = null
                }) { Text("Go back") }
            },
            dismissButton = { TextButton({ picked = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Titles(entries: List<Entry>, empty: String, open: (Entry) -> Unit, detail: (Entry) -> String = { "" }) {
    if (entries.isEmpty()) Text(empty)
    LazyColumn {
        items(entries, key = { it.key }) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { open(it) }.padding(12.dp)) {
                Text(it.title, Modifier.weight(1f), maxLines = 1)
                Text(detail(it), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun Binge(library: List<Entry>, open: (Entry) -> Unit) {
    var keys by remember { mutableStateOf(Options["binge", ""].split('\n').filter { it.isNotEmpty() }) }
    fun set(value: List<String>) { keys = value; Options.set("binge", value.joinToString("\n")) }
    val queued = keys.mapNotNull { key -> library.firstOrNull { it.key == key } }
    Text("Tick titles in the order you want to read them.")
    Button({ queued.firstOrNull()?.let(open) }, enabled = queued.isNotEmpty()) { Text(queued.firstOrNull()?.let { "Open ${it.title}" } ?: "The queue is empty") }
    LazyColumn {
        items(queued + library.filter { it.key !in keys }, key = { it.key }) { entry ->
            val place = keys.indexOf(entry.key)
            Row(Modifier.fillMaxWidth().clickable { set(if (place < 0) keys + entry.key else keys - entry.key) }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(place >= 0, { set(if (place < 0) keys + entry.key else keys - entry.key) })
                Text(if (place < 0) entry.title else "${place + 1}. ${entry.title}", maxLines = 1)
            }
        }
    }
}

@Composable
private fun <T> Ask(hint: String, find: (String) -> T, show: @Composable (T) -> Unit) {
    var text by remember { mutableStateOf("") }
    var asked by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf<Result<T>?>(null) }
    LaunchedEffect(asked) {
        answer = null
        if (asked.isNotBlank()) answer = withContext(Dispatchers.IO) { runCatching { find(asked.trim()) } }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(text, { text = it }, Modifier.width(420.dp).onEnter { if (text.isNotBlank()) asked = text }, singleLine = true, label = { Text(hint) })
        Button({ asked = text }, enabled = text.isNotBlank()) { Text("Find") }
    }
    val now = answer
    when {
        asked.isBlank() -> Unit
        now == null -> Text("Looking it up")
        now.isFailure -> Text("That did not work: ${now.exceptionOrNull()?.message}")
        else -> show(now.getOrThrow())
    }
}

@Composable
private fun VaultTool(store: Store) {
    var pin by remember { mutableStateOf(Options["vault_pin", ""]) }
    var entered by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    if (!Vault.unlocked) {
        Text(if (pin.isEmpty()) "Choose a PIN. Titles you put in the vault leave Home, Library, History and Updates until it is entered." else "Enter the PIN to see hidden titles.")
        val submit = {
            if (pin.isEmpty()) { pin = hashPin(entered); Options.set("vault_pin", pin); Vault.unlocked = true }
            else if (pinMatches(entered, pin)) Vault.unlocked = true
            else wrong = true
        }
        OutlinedTextField(entered, { entered = it; wrong = false }, Modifier.onEnter { if (entered.length >= 4) submit() }, singleLine = true, isError = wrong, label = { Text(if (wrong) "Wrong PIN" else "PIN, 4 or more characters") }, visualTransformation = PasswordVisualTransformation())
        Button(enabled = entered.length >= 4, onClick = {
            submit()
            entered = ""
        }) { Text(if (pin.isEmpty()) "Set PIN" else "Unlock") }
        return
    }
    OutlinedButton({ Vault.unlocked = false }) { Text("Lock now") }
    Text("Ticked titles are hidden while the vault is locked.", style = MaterialTheme.typography.bodySmall)
    LazyColumn {
        items(store.entries.filter { it.saved }.sortedBy { it.title.lowercase() }, key = { it.key }) { entry ->
            Row(Modifier.fillMaxWidth().clickable { Vault.toggle(entry.key) }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(entry.key in Vault.keys, { Vault.toggle(entry.key) })
                Text(entry.title, maxLines = 1)
            }
        }
    }
}

/** A page with a line of text under it, saved to Pictures. Opened with Q in the reader. */
@Composable
internal fun QuoteCard(url: String?, source: String, title: String, close: () -> Unit) {
    var quote by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Quote card") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(quote, { quote = it }, label = { Text("The line you want to keep") })
                if (result.isNotEmpty()) Text(result, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(enabled = url != null, onClick = {
                result = "Saving"
                scope.launch(Dispatchers.IO) {
                    result = runCatching {
                        val dir = java.io.File(System.getProperty("user.home"), "Pictures/TachiRedo").apply { mkdirs() }
                        val file = java.io.File(dir, "quote-${System.currentTimeMillis()}.png")
                        javax.imageio.ImageIO.write(quoteImage(readPicture(Ocr.bytesOf(url!!, source)), quote, title), "png", file)
                        "Saved as ${file.path}"
                    }.getOrElse { "That did not work: ${it.message}" }
                }
            }) { Text("Save picture") }
        },
        dismissButton = { TextButton(close) { Text("Close") } },
    )
}

internal fun readPicture(bytes: ByteArray): java.awt.image.BufferedImage =
    javax.imageio.ImageIO.read(bytes.inputStream()) ?: javax.imageio.ImageIO.read(
        org.jetbrains.skia.Image.makeFromEncoded(bytes).encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG)!!.bytes.inputStream(),
    )

internal fun quoteImage(page: java.awt.image.BufferedImage, quote: String, title: String): java.awt.image.BufferedImage {
    val width = 1080
    val pageHeight = (page.height * width.toLong() / page.width).toInt().coerceIn(1, 1620)
    val font = java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.PLAIN, 42)
    val measure = java.awt.image.BufferedImage(1, 1, java.awt.image.BufferedImage.TYPE_INT_RGB).createGraphics().getFontMetrics(font)
    val lines = mutableListOf<String>()
    listOf(quote.trim(), title).filter { it.isNotEmpty() }.forEach { block ->
        if (lines.isNotEmpty()) lines += ""
        var line = ""
        block.split(Regex("\\s+")).forEach { word ->
            val wider = if (line.isEmpty()) word else "$line $word"
            if (line.isNotEmpty() && measure.stringWidth(wider) > width - 120) { lines += line; line = word } else line = wider
        }
        lines += line
    }
    val out = java.awt.image.BufferedImage(width, pageHeight + lines.size * 56 + 120, java.awt.image.BufferedImage.TYPE_INT_RGB)
    val g = out.createGraphics()
    g.color = java.awt.Color(16, 16, 20)
    g.fillRect(0, 0, out.width, out.height)
    g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR)
    g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
    val srcHeight = (pageHeight * page.width.toLong() / width).toInt().coerceAtMost(page.height)
    g.drawImage(page, 0, 0, width, pageHeight, 0, 0, page.width, srcHeight, null)
    g.color = java.awt.Color.WHITE
    g.font = font
    lines.forEachIndexed { i, line -> g.drawString(line, (width - measure.stringWidth(line)) / 2, pageHeight + 100 + i * 56) }
    g.dispose()
    return out
}

private fun Modifier.onEnter(action: () -> Unit) = onPreviewKeyEvent {
    val enter = it.type == KeyEventType.KeyDown && (it.key == Key.Enter || it.key == Key.NumPadEnter)
    if (enter) action()
    enter
}
