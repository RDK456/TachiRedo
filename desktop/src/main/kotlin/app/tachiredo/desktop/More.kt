package app.tachiredo.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.koitharu.kotatsu.parsers.model.ContentType
import org.koitharu.kotatsu.parsers.model.MangaListFilter
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

/** What the saved chapters take up, one line per title, with a way to delete them. */
@Composable
internal fun DownloadsPage(store: Store) {
    var refresh by remember { mutableStateOf(0) }
    val groups = remember(refresh, Downloads.busy.size) {
        val root = File(Store.dataDir(), "downloads")
        root.listFiles().orEmpty().flatMap { src -> src.listFiles().orEmpty().map { src to it } }.map { (src, title) ->
            val entry = store.entries.firstOrNull { Downloads.safe(it.source) == src.name && Downloads.safe(it.url) == title.name }
            val chapters = title.listFiles().orEmpty().count { File(it, "done").exists() }
            Triple(entry?.title ?: title.name, title, chapters to title.walkTopDown().filter { it.isFile }.sumOf { it.length() })
        }.sortedBy { it.first.lowercase() }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Section(Icons.Rounded.Download, "Downloads") {
                OutlinedButton(enabled = groups.isNotEmpty(), onClick = { File(Store.dataDir(), "downloads").deleteRecursively(); refresh++ }) { Label("Delete all", Icons.Rounded.Delete) }
            }
        }
        item {
            Text(
                "${groups.sumOf { it.third.first }} chapters, ${"%.1f".format(groups.sumOf { it.third.second } / 1_048_576.0)} MB. In progress: ${Downloads.busy.size}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item { DialogueSearch(store) }
        if (groups.isEmpty()) item { Text("Nothing saved yet. Use the save icon on a chapter, or Download unread on a title.") }
        items(groups, key = { it.second.path }) { (name, folder, size) ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(name, maxLines = 1)
                    Text("${size.first} chapters · ${"%.1f".format(size.second / 1_048_576.0)} MB", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Tip("Delete") { IconButton(onClick = { folder.deleteRecursively(); refresh++ }) { Icon(Icons.Rounded.Delete, "Delete") } }
            }
        }
    }
}

/** Numbers about the library and reading, plus the library backup and the private-reading switch. */
@Composable
internal fun StatsCard(store: Store) {
    val saved = store.entries.filter { it.saved }
    val top = taste(saved.map { it.genres }, 5)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Section(Icons.Rounded.Insights, "Statistics")
        Text("${saved.size} titles · ${saved.sumOf { it.read.size }} chapters read · ${saved.count { it.lastReadAt > 0 }} started · ${saved.count { it.bookmarks.isNotEmpty() }} with bookmarks")
        if (top.isNotEmpty()) Text("Favourite genres: " + top.entries.joinToString { "${it.key} ${(it.value * 100).toInt()}%" }, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun PrivacyCard() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Rounded.VisibilityOff, null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text("Incognito reading")
            Text("Chapters opened are not added to history or marked read.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(Reading.incognito, { Reading.incognito = it })
    }
}

internal const val AUTO_CHAPTERS = 3

@Composable
internal fun AutoDownloadCard() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Rounded.Download, null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text("Save new chapters automatically")
            Text("When the Updates page finds unread chapters, the first $AUTO_CHAPTERS of each title are saved on this PC.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(Reading.autoDownload, { Reading.autoDownload = it })
    }
}

@Composable
internal fun BackupCard(store: Store) {
    var message by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Section(Icons.Rounded.Save, "Backup")
        Text("Saves the library, read marks, bookmarks and notes of this PC to a file, and brings them back.", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = {
                val dialog = FileDialog(null as Frame?, "Save the backup as", FileDialog.SAVE).apply { file = "tachiredo-backup.json"; isVisible = true }
                val target = File(dialog.directory ?: return@Button, dialog.file ?: return@Button)
                message = runCatching {
                    target.writeText(Json.encodeToString(ListSerializer(Entry.serializer()), store.entries))
                    "Saved ${store.entries.size} titles"
                }.getOrElse { "Could not save: ${it.message}" }
            }) { Label("Save backup", Icons.Rounded.Save) }
            OutlinedButton(onClick = {
                val dialog = FileDialog(null as Frame?, "Pick a backup", FileDialog.LOAD).apply { isVisible = true }
                val source = File(dialog.directory ?: return@OutlinedButton, dialog.file ?: return@OutlinedButton)
                message = runCatching {
                    val back = Json { ignoreUnknownKeys = true }.decodeFromString(ListSerializer(Entry.serializer()), source.readText())
                    // What is in the backup wins for the titles it holds; the rest stays
                    store.replace(store.entries.filter { e -> back.none { it.key == e.key } } + back)
                    "Restored ${back.size} titles"
                }.getOrElse { "Could not restore: ${it.message}" }
            }) { Label("Restore backup", Icons.Rounded.Download) }
            OutlinedButton(onClick = {
                val dialog = FileDialog(null as Frame?, "Pick a Komikku or Mihon backup (.tachibk)", FileDialog.LOAD).apply { isVisible = true }
                val source = File(dialog.directory ?: return@OutlinedButton, dialog.file ?: return@OutlinedButton)
                message = runCatching { restoreKomikku(store, source.readBytes()) }.getOrElse { "Could not restore: ${it.message}" }
            }) { Label("Restore Komikku backup", Icons.Rounded.Download) }
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
        Text("Titles from sources only the phone has are kept; Scan and fix on the Library page finds them on this PC's sources.", style = MaterialTheme.typography.bodySmall)
        var clearing by remember { mutableStateOf(false) }
        OutlinedButton(onClick = { clearing = true }) { Label("Remove all titles from this PC", Icons.Rounded.Delete) }
        if (clearing) androidx.compose.material3.AlertDialog(
            onDismissRequest = { clearing = false },
            title = { Text("Remove all ${store.entries.size} titles from this PC?") },
            text = { Text("Your phone and the sync server are not changed. The next sync brings back what they have, duplicates included.\n\nA copy is saved first, and Restore backup can bring it back.") },
            confirmButton = {
                Button(onClick = {
                    clearing = false
                    message = runCatching {
                        val copy = File(Store.dataDir(), "library-before-clear-${System.currentTimeMillis()}.json")
                        copy.writeText(Json.encodeToString(ListSerializer(Entry.serializer()), store.entries))
                        store.replace(emptyList())
                        "Removed. Copy saved as ${copy.path}"
                    }.getOrElse { "Nothing was removed: ${it.message}" }
                }) { Text("Remove") }
            },
            dismissButton = { OutlinedButton(onClick = { clearing = false }) { Text("Cancel") } },
        )
    }
}

/** The library of a Komikku, Mihon or TachiRedo backup file (.tachibk), added to this one. */
private fun restoreKomikku(store: Store, bytes: ByteArray): String {
    val byId = Sources.all.associateBy { sourceId(it.name) }
    val before = store.entries.count { it.saved }
    val (all, _) = importBackup(bytes, store.entries) { byId[it]?.name ?: Suwayomi.nameFor(it) }
    store.replace(Suwayomi.adopt(all))
    return "The backup holds $lastFileFavorites library titles; ${all.count { it.saved } - before} added, ${all.count { it.saved }} in all."
}

/** One search across many sources: each answers in its own row. */
@Composable
internal fun GlobalSearch(open: (Entry) -> Unit, english: Boolean, adult: Boolean, start: String = "") {
    var text by remember { mutableStateOf(start) }
    var query by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    var results by remember { mutableStateOf<List<Pair<String, List<Entry>>>?>(null) }
    var running by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(start) {
        if (start.isBlank()) return@LaunchedEffect
        query = start
        running = true
        results = withContext(Dispatchers.IO) { searchAll(start, english, adult) }
        running = false
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(text, { text = it }, placeholder = { Text("Search every source") }, singleLine = true, leadingIcon = { Icon(Icons.Rounded.Language, null) }, modifier = Modifier.width(420.dp))
            Button(enabled = !running && text.isNotBlank(), onClick = {
                query = text.trim()
                running = true
                scope.launch {
                    results = withContext(Dispatchers.IO) { searchAll(query, english, adult) }
                    running = false
                }
            }) { Label("Search") }
            if (running) CircularProgressIndicator(Modifier.width(24.dp))
        }
        results?.let { rows ->
            if (rows.isEmpty()) Text("Nothing found for \"$query\".")
            rows.forEach { (source, found) ->
                Shelf(Icons.Rounded.Language, source) {
                    items(found, key = { it.key }) { androidx.compose.foundation.layout.Box(Modifier.width(150.dp)) { PlainCover(it) { open(it) } } }
                }
            }
        }
    }
}

/** Every source, the ones that answer most first; with nothing found, once more under the title's other names. */
private suspend fun searchAll(query: String, english: Boolean, adult: Boolean): List<Pair<String, List<Entry>>> {
    searchOnce(query, english, adult).takeIf { it.isNotEmpty() }?.let { return it }
    for (other in WebCover.aliases(Replacement.names(query, emptyList())).filterNot { Replacement.sameTitle(it, query) }.take(2)) {
        searchOnce(other, english, adult).takeIf { it.isNotEmpty() }?.let { return it }
    }
    return emptyList()
}

private suspend fun searchOnce(query: String, english: Boolean, adult: Boolean): List<Pair<String, List<Entry>>> = coroutineScope {
    val gate = Semaphore(4)
    Sources.all.filter { (!english || it.locale == "en") && (adult || it.contentType != ContentType.HENTAI) }.sortedByDescending { SourceHealth.of(it.name) ?: 75 }.map { source ->
        async {
            gate.withPermit {
                runCatching {
                    withTimeoutOrNull(15_000) {
                        val parser = Sources.parser(source)
                        parser.getList(0, parser.availableSortOrders.first(), MangaListFilter(query = query)).take(12).map { it.toEntry() }
                    }
                }.getOrNull().orEmpty().let { source.title to it }
            }
        }
    }.awaitAll().filter { it.second.isNotEmpty() }
}

@Composable
internal fun AppearanceCard() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Section(Icons.Rounded.Palette, "Look")
        Text("Accent colour. F11 fills the screen.", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Accent.choices.forEach { (name, color) ->
                Tip(name) {
                    Box(
                        Modifier.size(34.dp).clip(androidx.compose.foundation.shape.CircleShape).background(color)
                            .then(if (Accent.name == name) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, androidx.compose.foundation.shape.CircleShape) else Modifier)
                            .clickable { Accent.pick(name) },
                    )
                }
            }
        }
    }
}

/** A PIN asked for when the app opens. Kept only as a salted hash. */
internal object Lock {
    private val file get() = File(Store.dataDir(), "lock.txt")
    var enabled by mutableStateOf(file.exists())
        private set
    var open by mutableStateOf(!file.exists())

    private fun hash(pin: String, salt: String) =
        java.security.MessageDigest.getInstance("SHA-256").digest("$salt:$pin".toByteArray()).joinToString("") { "%02x".format(it) }

    fun set(pin: String) {
        val salt = java.util.UUID.randomUUID().toString()
        file.parentFile.mkdirs()
        file.writeText("$salt\n${hash(pin, salt)}")
        enabled = true
    }

    fun clear() { file.delete(); enabled = false; open = true }

    /** Any key or mouse use; "Lock after being idle" counts from the last one. */
    @Volatile var lastUse = System.currentTimeMillis()
    fun touch() { lastUse = System.currentTimeMillis() }

    /** Locks the app again when it has been left alone for the chosen minutes. */
    suspend fun watch() {
        while (true) {
            kotlinx.coroutines.delay(15_000)
            val minutes = Options["lock_idle", "0"].toLongOrNull() ?: 0
            if (enabled && open && minutes > 0 && System.currentTimeMillis() - lastUse > minutes * 60_000) open = false
        }
    }

    fun tryOpen(pin: String): Boolean {
        val (salt, expected) = runCatching { file.readLines() }.getOrNull()?.takeIf { it.size >= 2 } ?: return true.also { open = true }
        return (hash(pin, salt) == expected).also { if (it) open = true }
    }
}

@Composable
internal fun LockScreen() {
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(Icons.Rounded.Lock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(44.dp))
            Text("TachiRedo is locked", style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(
                pin, { pin = it; wrong = false }, singleLine = true, isError = wrong, placeholder = { Text("PIN") },
                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                supportingText = { if (wrong) Text("Wrong PIN") },
            )
            Button(onClick = { wrong = !Lock.tryOpen(pin); pin = "" }) { Label("Unlock", Icons.Rounded.LockOpen) }
        }
    }
}

@Composable
internal fun LockCard() {
    var pin by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Section(Icons.Rounded.Lock, "App lock")
        Text(if (Lock.enabled) "A PIN is asked for when the app opens." else "Ask for a PIN when the app opens.", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(pin, { pin = it }, singleLine = true, placeholder = { Text("New PIN") }, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
            Button(enabled = pin.length >= 4, onClick = { Lock.set(pin); pin = "" }) { Label("Set PIN", Icons.Rounded.Lock) }
            if (Lock.enabled) OutlinedButton(onClick = { Lock.clear() }) { Label("Turn off", Icons.Rounded.LockOpen) }
        }
    }
}

/**
 * Keeps the phone and this PC level without a button: a few seconds after something is read here, and every minute and
 * a half otherwise, the library goes through the user's Telegram bot (when one is set up).
 */
internal object AutoSync {
    private val file get() = File(Store.dataDir(), "autosync.txt")
    var enabled by mutableStateOf(runCatching { file.readText().trim() != "off" }.getOrDefault(true))
        private set
    var status by mutableStateOf("")
        private set
    private val kicks = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
    private val lock = kotlinx.coroutines.sync.Mutex()

    fun set(on: Boolean) { enabled = on; runCatching { file.parentFile.mkdirs(); file.writeText(if (on) "on" else "off") } }

    /** Something changed here: sync soon. */
    fun kick() { kicks.trySend(Unit) }

    /** One sync, never two at once. */
    suspend fun now(store: Store, pull: Boolean = true, push: Boolean = true): String = lock.withLock {
        status = "Syncing…"
        val result = withContext(Dispatchers.IO) { syncRemote(store, pull, push) }
        status = "$result (${java.time.LocalTime.now().withNano(0)})"
        println("sync: $status")
        result
    }

    suspend fun run(store: Store) {
        delay(5_000)
        var kicked = true
        // What the library looked like at the last sync, so a change made anywhere in the app is sent too
        var synced: Any? = null
        while (true) {
            // WebDAV can be asked cheaply whether anything changed, so it is asked often and synced only then
            val webdav = Drive.service == "webdav" || Drive.service == "cloudflare"
            if (enabled && syncReady && (kicked || !webdav || store.entries.toList() != synced || !withContext(Dispatchers.IO) { WebDav.unchanged() })) {
                // Taken before the sync: something read while it runs is sent by the next one
                synced = store.entries.toList()
                runCatching { now(store) }
            }
            kicked = withTimeoutOrNull(if (webdav) 8_000 else 90_000) { kicks.receive(); true } == true
            if (kicked) delay(if (webdav) 2_000 else 8_000)
        }
    }
}

@Composable
internal fun AutoSyncRow() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text("Keep in sync automatically")
            Text(AutoSync.status.ifEmpty { if (Drive.service == "webdav" || Drive.service == "cloudflare") "Live: changes travel in about 10 seconds." else "Right after you read, and every minute and a half." }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(AutoSync.enabled, { AutoSync.set(it) })
    }
}
