package app.tachiredo.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.awt.Desktop
import java.io.File

/** The settings that are one word or one number each, kept in one small file; [Options.get] changes the screen as soon as it is set. */
object Options {
    private val file get() = File(Store.dataDir(), "options.json")
    private val map = mutableStateMapOf<String, String>().also { m ->
        runCatching { m.putAll(Json.decodeFromString<Map<String, String>>(file.readText())) }
    }

    operator fun get(key: String, default: String) = map[key] ?: default
    fun set(key: String, value: String) {
        map[key] = value
        runCatching { file.parentFile.mkdirs(); file.writeText(Json.encodeToString(kotlinx.serialization.serializer<Map<String, String>>(), map.toMap())) }
    }
    fun keysWith(prefix: String) = map.keys.filter { it.startsWith(prefix) }
    fun reset() { map.clear(); runCatching { file.delete() } }

    /** Interface size, as a share of the normal size. */
    val scale get() = (this["scale", "100"].toIntOrNull() ?: 100).coerceIn(80, 200) / 100f
    val amoled get() = this["amoled", "off"] == "on"
    val pageCount get() = this["pagecount", "on"] == "on"
    val readerBackground get() = when (this["readerbg", "black"]) { "gray" -> Color(0xFF2A2A2E); "white" -> Color(0xFFF5F5F5); else -> Color.Black }
}

@Composable
private fun OptionToggle(title: String, summary: String, key: String, default: String = "off") {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(Options[key, default] == "on", { Options.set(key, if (it) "on" else "off") })
    }
}

@Composable
private fun OptionChoice(title: String, key: String, default: String, choices: List<Pair<String, String>>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            choices.forEach { (value, label) -> FilterChip(Options[key, default] == value, { Options.set(key, value) }, { Text(label) }) }
        }
    }
}

@Composable
internal fun LookCard() {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        OptionChoice("Interface size", "scale", "100", listOf("85" to "85%", "100" to "100%", "115" to "115%", "130" to "130%", "150" to "150%"))
        OptionChoice("Theme", "look", "Paper", (listOf("Paper") + Accent.backgrounds.keys).map { it to it })
        OptionToggle("Pure black background", "Saves power on OLED screens.", "amoled")
    }
}

@Composable
internal fun ReaderOptionsCard() {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        OptionChoice("Reader background", "readerbg", "black", listOf("black" to "Black", "gray" to "Dark gray", "white" to "White"))
        OptionToggle("Page counter", "Show \"3 / 20\" over the page.", "pagecount", "on")
        OptionToggle("Swap the tap sides", "Left tap goes forward and right tap goes back.", "tap_invert")
        OptionToggle("Hide the toolbar while reading", "A bigger page. Esc goes back.", "reader_fullscreen")
        OptionToggle("Sharpen blurry pages", "Crisper lines on low-resolution scans.", "sharpen")
        OptionToggle("Page-turn animation", "The leaf that swings when a page turns.", "page_turn", "on")
        OptionToggle("Go on to the next chapter at the last page", "Forward at the end opens the next chapter; back at the start opens the one before.", "auto_next")
        OptionToggle("Skip chapters already read", "Next goes to the next unread chapter.", "skip_read")
        OptionChoice("Fit pages to", "fit", "screen", listOf("screen" to "Screen", "width" to "Width"))
        OptionChoice("Side padding in scroll mode", "side_padding", "0", listOf("0" to "None", "24" to "Small", "64" to "Medium", "120" to "Large"))
    }
}

@Composable
internal fun AdvancedOptionsCard() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { runCatching { Desktop.getDesktop().open(Store.dataDir().also { it.mkdirs() }) } }) { Label("Open the data folder", Icons.Rounded.Info) }
        Text(Store.dataDir().path, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick = { Options.reset() }) { Label("Reset these options", Icons.Rounded.Info) }
    }
}

@Composable
internal fun InterfaceOptionsCard() {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        OptionToggle("Tab labels", "Show the name next to each tab icon.", "tab_labels", "on")
        OptionToggle("Hide the Updates tab", "Updates stay reachable from Home.", "hide_updates")
        OptionToggle("Hide the History tab", "History stays reachable from Home.", "hide_history")
        OptionToggle("Confirm before closing", "Ask once before the app closes.", "confirm_exit")
    }
}

@Composable
internal fun BrowseOptionsCard() {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        OptionToggle("English sources only", "The default for the Browse list.", "english_only", "on")
        OptionToggle("Show 18+ sources", "The default for the Browse list.", "show_adult")
        OptionToggle("Switch source by itself", "When a library title will not load, it moves to the source that has the most of it.", "auto_switch")
        OptionToggle("Install missing extensions by themselves", "When your library holds titles from a source that has no extension here, the engine installs it from your repositories.", "autoext", "on")
        OptionToggle("Hide titles already in the library", "Browse results leave out titles you have saved.", "hide_in_library")
    }
}

@Composable
internal fun DeleteOptionCard() {
    OptionToggle("Delete a saved chapter after reading it", "Frees the space once the chapter is read.", "delete_after_read")
}

@Composable
internal fun LibraryOptionsCard() {
    var name by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(Options["start_category", ""]) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        OptionToggle("Update only titles I have started", "Updates leaves out titles with nothing read.", "update_started")
        OptionToggle("Fix covers while updating", "A cover that will not load is looked up again.", "repair_covers", "on")
        OptionChoice("Chapters saved per title", "auto_count", "3", listOf("1" to "1", "3" to "3", "5" to "5", "10" to "10"))
        androidx.compose.material3.OutlinedTextField(
            name, { value -> name = value; Options.set("start_category", value.trim()) }, label = { Text("Category the Library opens on (empty for all)") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
internal fun DownloadOptionsCard() {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        OptionToggle("Save pages as WebP", "Takes less space. Pages that would grow stay as they are.", "dl_webp")
        OptionChoice("Pages saved at the same time", "dl_pages", "3", listOf("1" to "1", "3" to "3", "5" to "5", "8" to "8"))
    }
}

/** Saves the library to a file in the data folder every few days and keeps the newest few, when asked to in Settings. */
internal object AutoBackup {
    private val folder get() = File(Store.dataDir(), "backups")

    suspend fun run(store: Store) {
        kotlinx.coroutines.delay(30_000)
        while (true) {
            val days = Options["backup_days", "0"].toLongOrNull() ?: 0
            val last = Options["backup_last", "0"].toLongOrNull() ?: 0
            if (days > 0 && System.currentTimeMillis() - last >= days * 86_400_000) runCatching { now(store) }
            kotlinx.coroutines.delay(30 * 60_000L)
        }
    }

    fun now(store: Store): String {
        folder.mkdirs()
        val file = File(folder, "tachiredo-backup-${java.time.LocalDate.now()}-${System.currentTimeMillis() % 100000}.json")
        file.writeText(Json.encodeToString(kotlinx.serialization.builtins.ListSerializer(Entry.serializer()), store.entries))
        folder.listFiles { f -> f.name.startsWith("tachiredo-backup-") }.orEmpty().sortedByDescending { it.lastModified() }
            .drop((Options["backup_keep", "5"].toIntOrNull() ?: 5).coerceAtLeast(1)).forEach { it.delete() }
        Options.set("backup_last", System.currentTimeMillis().toString())
        return "Saved ${store.entries.size} titles to ${file.name}"
    }
}

@Composable
internal fun BackupOptionsCard(store: Store) {
    var message by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        OptionChoice("Back up by itself", "backup_days", "0", listOf("0" to "Off", "1" to "Every day", "3" to "Every 3 days", "7" to "Every week"))
        OptionChoice("Backups kept", "backup_keep", "5", listOf("3" to "3", "5" to "5", "10" to "10"))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { message = runCatching { AutoBackup.now(store) }.getOrElse { "Failed: ${it.message}" } }) { Label("Back up now", Icons.Rounded.Info) }
            OutlinedButton(onClick = { runCatching { File(Store.dataDir(), "backups").also { it.mkdirs() }.let(Desktop.getDesktop()::open) } }) { Label("Open the backups folder", Icons.Rounded.Info) }
        }
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
internal fun NetworkOptionsCard() {
    var proxy by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(Options["proxy", ""]) }
    var agent by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(Options["user_agent", ""]) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        androidx.compose.material3.OutlinedTextField(proxy, { v -> proxy = v; Options.set("proxy", v.trim()) }, label = { Text("Proxy (host:port, empty for none)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        androidx.compose.material3.OutlinedTextField(agent, { v -> agent = v; Options.set("user_agent", v.trim()) }, label = { Text("User agent (empty for the default)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Text("Both apply to sources from the next request on.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun CleanupCard(store: Store) {
    var message by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    var sure by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { sure = "history" }) { Label("Clear reading history", Icons.Rounded.Info) }
            OutlinedButton(onClick = { sure = "chapters" }) { Label("Delete all saved chapters", Icons.Rounded.Info) }
        }
        sure?.let {
            Text(if (it == "history") "This empties Continue reading and History. Read marks stay." else "This deletes every chapter saved on this PC.", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.Button(onClick = {
                    message = if (it == "history") { store.replace(store.entries.map { e -> e.copy(lastReadAt = 0, lastChapter = null) }); "History cleared" }
                    else { File(Store.dataDir(), "downloads").deleteRecursively(); "Saved chapters deleted" }
                    sure = null
                }) { Text("Yes, do it") }
                OutlinedButton(onClick = { sure = null }) { Text("Cancel") }
            }
        }
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
internal fun SecurityOptionsCard() {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        OptionChoice("Lock again after being idle", "lock_idle", "0", listOf("0" to "Never", "1" to "1 min", "5" to "5 min", "15" to "15 min", "60" to "1 hour"))
        OptionToggle("Incognito for 18+ sources only", "Nothing from an 18+ source is added to history or marked read.", "incognito_adult")
    }
}

@Composable
internal fun TrackingOptionsCard() {
    OptionToggle("Update trackers after a chapter is read", "Sends the chapter number to every tracker you are signed in to.", "track_auto", "on")
}
