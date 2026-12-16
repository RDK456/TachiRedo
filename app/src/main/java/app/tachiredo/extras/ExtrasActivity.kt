package app.tachiredo.extras

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import coil3.compose.AsyncImage
import com.hippo.unifile.UniFile
import eu.kanade.presentation.theme.TachiyomiTheme
import eu.kanade.tachiyomi.data.backup.create.BackupCreateJob
import eu.kanade.tachiyomi.data.backup.create.BackupCreator
import eu.kanade.tachiyomi.data.backup.create.BackupOptions
import eu.kanade.tachiyomi.data.backup.restore.BackupRestoreJob
import eu.kanade.tachiyomi.data.backup.restore.RestoreOptions
import eu.kanade.tachiyomi.ui.base.activity.BaseActivity
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.history.interactor.GetHistory
import tachiyomi.domain.history.interactor.GetNextChapters
import tachiyomi.domain.manga.interactor.GetFavorites
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.storage.service.StorageManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.Calendar

/** Small tools that belong to no single screen: time to read, binge queue, characters, anime, the year, the vault. */
class ExtrasActivity : BaseActivity() {
    private enum class Tool(val label: String, val icon: ImageVector) {
        TIME("I have a few minutes", Icons.Outlined.Timer),
        BINGE("Binge queue", Icons.AutoMirrored.Outlined.PlaylistPlay),
        CHARACTERS("Who is in this?", Icons.Outlined.People),
        ANIME("Where did the anime end?", Icons.Outlined.Movie),
        YEAR("My year in manga", Icons.Outlined.CalendarMonth),
        VAULT("Private vault", Icons.Outlined.Lock),
        SHRINK("Make downloads smaller", Icons.Outlined.Compress),
        TIME_MACHINE("Time machine", Icons.Outlined.History),
    }

    private val queue: Preference<String>
        get() = Injekt.get<PreferenceStore>().getString(Preference.appStateKey("tachiredo_binge"), "")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val start = intent.getStringExtra("title").orEmpty()
        setContent {
            TachiyomiTheme {
                Surface(Modifier.fillMaxSize()) {
                    var tool by remember { mutableStateOf(if (start.isEmpty()) null else Tool.CHARACTERS) }
                    BackHandler(tool != null && start.isEmpty()) { tool = null }
                    Column(Modifier.safeDrawingPadding()) {
                        Text(tool?.label ?: "TachiRedo extras", Modifier.padding(20.dp), style = MaterialTheme.typography.headlineSmall)
                        when (tool) {
                            null -> Tool.entries.forEach {
                                ListItem(
                                    { Text(it.label) },
                                    Modifier.clickable { tool = it },
                                    leadingContent = { Icon(it.icon, null, tint = MaterialTheme.colorScheme.primary) },
                                )
                            }
                            Tool.TIME -> Time()
                            Tool.BINGE -> Binge()
                            Tool.CHARACTERS -> Characters(start)
                            Tool.ANIME -> Anime()
                            Tool.YEAR -> Year()
                            Tool.VAULT -> VaultPage()
                            Tool.SHRINK -> ShrinkPage()
                            Tool.TIME_MACHINE -> TimeMachine()
                        }
                    }
                }
            }
        }
    }

    private fun read(manga: Manga) {
        lifecycleScope.launch {
            val next = withIOContext { Injekt.get<GetNextChapters>().await(manga.id).firstOrNull() }
            if (next == null) {
                toast("Nothing unread in ${manga.title}")
            } else {
                startActivity(ReaderActivity.newIntent(this@ExtrasActivity, manga.id, next.id))
            }
        }
    }

    @Composable
    private fun library(): List<Manga> {
        val list by produceState(emptyList<Manga>()) {
            val hidden = if (Vault.unlocked.value) emptySet() else Vault.ids.get()
            value = withIOContext {
                Injekt.get<GetFavorites>().await().filter { it.id.toString() !in hidden }.sortedBy { it.title.lowercase() }
            }
        }
        return list
    }

    @Composable
    private fun Time() {
        var minutes by remember { mutableStateOf(10) }
        val all = library()
        val fitting by produceState<List<Pair<Manga, Int>>?>(null, all) {
            value = withIOContext {
                all.mapNotNull { manga ->
                    if (Injekt.get<GetNextChapters>().await(manga.id).isEmpty()) return@mapNotNull null
                    manga to chapterMinutes(Injekt.get<GetHistory>().await(manga.id).map { it.readDuration })
                }
            }
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(5, 10, 20, 45).forEach { FilterChip(minutes == it, { minutes = it }, { Text("$it min") }) }
        }
        val shown = fitting?.filter { it.second <= minutes }
        if (shown == null) Text("Looking through your library", Modifier.padding(20.dp))
        if (shown?.isEmpty() == true) Text("No unread chapter fits in $minutes minutes.", Modifier.padding(20.dp))
        LazyColumn {
            items(shown.orEmpty()) { (manga, time) ->
                ListItem({ Text(manga.title) }, Modifier.clickable { read(manga) }, supportingContent = { Text("Next chapter, about $time min") })
            }
        }
    }

    @Composable
    private fun Binge() {
        val all = library()
        var ids by remember { mutableStateOf(queue.get().split(',').mapNotNull { it.toLongOrNull() }) }
        fun set(value: List<Long>) {
            ids = value
            queue.set(value.joinToString(","))
        }
        val scope = rememberCoroutineScope()
        val queued = ids.mapNotNull { id -> all.firstOrNull { it.id == id } }
        Button(
            modifier = Modifier.padding(horizontal = 16.dp),
            enabled = queued.isNotEmpty(),
            onClick = {
                scope.launch {
                    val manga = withIOContext { queued.firstOrNull { Injekt.get<GetNextChapters>().await(it.id).isNotEmpty() } }
                    if (manga == null) toast("Everything in the queue is read") else read(manga)
                }
            },
        ) { Text("Continue the binge") }
        Text("Tick titles in the order you want to read them.", Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall)
        LazyColumn {
            items(queued + all.filter { it.id !in ids }, key = { it.id }) { manga ->
                val place = ids.indexOf(manga.id)
                ListItem(
                    { Text(if (place < 0) manga.title else "${place + 1}. ${manga.title}") },
                    Modifier.clickable { set(if (place < 0) ids + manga.id else ids - manga.id) },
                    leadingContent = { Checkbox(place >= 0, null) },
                )
            }
        }
    }

    @Composable
    private fun <T> Ask(start: String, hint: String, find: (String) -> T, show: @Composable (T) -> Unit) {
        var text by remember { mutableStateOf(start) }
        var asked by remember { mutableStateOf(start) }
        var answer by remember { mutableStateOf<Result<T>?>(null) }
        LaunchedEffect(asked) {
            answer = null
            if (asked.isNotBlank()) answer = runCatching { withIOContext { find(asked.trim()) } }
        }
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(text, { text = it }, Modifier.weight(1f), singleLine = true, label = { Text(hint) })
            TextButton({ asked = text }) { Text("Find") }
        }
        val now = answer
        when {
            asked.isBlank() -> Unit
            now == null -> Text("Looking it up", Modifier.padding(20.dp))
            now.isFailure -> Text("That did not work: ${now.exceptionOrNull()?.message}", Modifier.padding(20.dp))
            else -> show(now.getOrThrow())
        }
    }

    @Composable
    private fun Characters(start: String) {
        Ask(start, "Title", Lookups::characters) { found ->
            if (found.isEmpty()) Text("AniList has no characters for this title.", Modifier.padding(20.dp))
            LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                items(found) {
                    ListItem(
                        { Text(it.name) },
                        supportingContent = { Text(it.role) },
                        leadingContent = {
                            AsyncImage(it.image, null, Modifier.size(56.dp).clip(MaterialTheme.shapes.medium), contentScale = ContentScale.Crop)
                        },
                    )
                }
            }
        }
    }

    @Composable
    private fun Anime() {
        Ask("", "Title", Lookups::animeEnd) { Text(it, Modifier.padding(20.dp)) }
    }

    @Composable
    private fun Year() {
        val year = Calendar.getInstance().get(Calendar.YEAR)
        val stats by produceState<Wrapped?>(null) {
            value = withIOContext {
                val calendar = Calendar.getInstance()
                val hidden = if (Vault.unlocked.value) emptySet() else Vault.ids.get()
                val rows = Injekt.get<GetHistory>().subscribe("", null, null, null).first()
                    .filter { it.mangaId.toString() !in hidden }
                    .groupBy { it.mangaId }
                    .flatMap { (id, latest) ->
                        val title = latest.first().title
                        Injekt.get<GetHistory>().await(id).mapNotNull { h ->
                            val at = h.readAt ?: return@mapNotNull null
                            calendar.time = at
                            Read(title, calendar.get(Calendar.YEAR), h.readDuration)
                        }
                    }
                wrapped(rows, year)
            }
        }
        val now = stats ?: return Text("Counting", Modifier.padding(20.dp))
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("$year", style = MaterialTheme.typography.displayMedium)
            Text("${now.chapters} chapters opened", style = MaterialTheme.typography.titleLarge)
            Text("${now.minutes / 60} hours ${now.minutes % 60} minutes of reading", style = MaterialTheme.typography.titleLarge)
            if (now.top.isNotEmpty()) Text("Most read", style = MaterialTheme.typography.titleMedium)
            now.top.forEachIndexed { i, (title, count) -> Text("${i + 1}. $title ($count chapters)") }
        }
    }

    @Composable
    private fun VaultPage() {
        val open by Vault.unlocked.collectAsStateValue()
        var entered by remember { mutableStateOf("") }
        var hasPin by remember { mutableStateOf(Vault.pin.get().isNotEmpty()) }
        if (!open) {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (hasPin) "Enter the PIN to see hidden titles." else "Choose a PIN. Titles you put in the vault leave the library, history and updates until it is entered.")
                OutlinedTextField(
                    entered,
                    { entered = it },
                    Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("PIN, 4 or more characters") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                )
                Button(enabled = entered.length >= 4, onClick = {
                    if (!hasPin) {
                        Vault.pin.set(hashPin(entered))
                        hasPin = true
                        Vault.unlocked.value = true
                    } else if (pinMatches(entered, Vault.pin.get())) {
                        Vault.unlocked.value = true
                    } else {
                        toast("Wrong PIN")
                    }
                    entered = ""
                }) { Text(if (hasPin) "Unlock" else "Set PIN") }
            }
            return
        }
        Button(onClick = { Vault.unlocked.value = false }, modifier = Modifier.padding(horizontal = 16.dp)) { Text("Lock now") }
        Text("Ticked titles are hidden while the vault is locked.", Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall)
        val all = library()
        var hidden by remember { mutableStateOf(Vault.ids.get()) }
        LazyColumn {
            items(all, key = { it.id }) { manga ->
                val id = manga.id.toString()
                ListItem(
                    { Text(manga.title) },
                    Modifier.clickable {
                        hidden = if (id in hidden) hidden - id else hidden + id
                        Vault.ids.set(hidden)
                    },
                    leadingContent = { Checkbox(id in hidden, null) },
                )
            }
        }
    }

    @Composable
    private fun ShrinkPage() {
        val scope = rememberCoroutineScope()
        var status by remember { mutableStateOf<String?>(null) }
        var busy by remember { mutableStateOf(false) }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Saves downloaded pages again as WebP, only where that makes them clearly smaller. Chapters saved as CBZ are skipped. Keep this screen open; do it while nothing is downloading.")
            Button(enabled = !busy, onClick = {
                val root = Injekt.get<StorageManager>().getDownloadsDirectory()
                if (root == null) {
                    status = "There is no downloads folder"
                    return@Button
                }
                busy = true
                scope.launch {
                    val result = withIOContext { Shrink.folder(root) { status = "Looking at page $it" } }
                    status = "${result.pages} pages made smaller, ${result.savedBytes / 1_048_576} MB freed"
                    busy = false
                }
            }) { Text("Start") }
            status?.let { Text(it) }
        }
    }

    @Composable
    private fun TimeMachine() {
        var version by remember { mutableStateOf(0) }
        val files by produceState(emptyList<UniFile>(), version) {
            value = withIOContext {
                Injekt.get<StorageManager>().getAutomaticBackupsDirectory()?.listFiles().orEmpty()
                    .filter { it.name?.endsWith(".tachibk") == true }
                    .sortedByDescending { it.lastModified() }
            }
        }
        var picked by remember { mutableStateOf<UniFile?>(null) }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Your library as it was on a saved day. Bringing a day back adds what is missing and restores read marks; it removes nothing.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val dir = Injekt.get<StorageManager>().getAutomaticBackupsDirectory()
                    val file = dir?.createFile(BackupCreator.getFilename())
                    if (file == null) {
                        toast("Choose a storage folder in Settings, Data and storage first")
                    } else {
                        BackupCreateJob.startNow(this@ExtrasActivity, file.uri, BackupOptions())
                        toast("Saving. It appears here in a moment.")
                    }
                }) { Text("Save today") }
                TextButton({ version++ }) { Text("Refresh") }
            }
            if (files.isEmpty()) Text("No saved days yet. The app also saves them by itself if automatic backups are on.")
        }
        LazyColumn {
            items(files) { file ->
                ListItem(
                    { Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(file.lastModified()))) },
                    Modifier.clickable { picked = file },
                    supportingContent = { Text("${file.length() / 1024} KB") },
                )
            }
        }
        picked?.let { file ->
            AlertDialog(
                onDismissRequest = { picked = null },
                title = { Text("Bring this day back?") },
                text = { Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(file.lastModified()))) },
                confirmButton = {
                    TextButton({
                        BackupRestoreJob.start(this@ExtrasActivity, file.uri, RestoreOptions(appSettings = false, sourceSettings = false))
                        picked = null
                    }) { Text("Bring back") }
                },
                dismissButton = { TextButton({ picked = null }) { Text("Cancel") } },
            )
        }
    }

    @Composable
    private fun <T> kotlinx.coroutines.flow.StateFlow<T>.collectAsStateValue() =
        produceState(value) { collect { this@produceState.value = it } }

    companion object {
        fun intent(context: Context, title: String? = null): Intent =
            Intent(context, ExtrasActivity::class.java).putExtra("title", title)
    }
}
