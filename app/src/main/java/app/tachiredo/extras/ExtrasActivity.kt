package app.tachiredo.extras

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Balance
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Healing
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Spellcheck
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Swipe
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material.icons.outlined.ViewComfy
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Watch
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import app.tachiredo.reader.PageHash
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
        GUIDE("How to use", Icons.AutoMirrored.Outlined.HelpOutline),
        TIME("I have a few minutes", Icons.Outlined.Timer),
        BINGE("Binge queue", Icons.AutoMirrored.Outlined.PlaylistPlay),
        CHARACTERS("Who is in this?", Icons.Outlined.People),
        ANIME("Where did the anime end?", Icons.Outlined.Movie),
        YEAR("My year in manga", Icons.Outlined.CalendarMonth),
        VAULT("Private vault", Icons.Outlined.Lock),
        SHRINK("Make downloads smaller", Icons.Outlined.Compress),
        TIME_MACHINE("Time machine", Icons.Outlined.History),
        FIND("Find a page from a screenshot", Icons.Outlined.ImageSearch),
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
                            Tool.GUIDE -> Guide()
                            Tool.TIME -> Time()
                            Tool.BINGE -> Binge()
                            Tool.CHARACTERS -> Characters(start)
                            Tool.ANIME -> Anime()
                            Tool.YEAR -> Year()
                            Tool.VAULT -> VaultPage()
                            Tool.SHRINK -> ShrinkPage()
                            Tool.TIME_MACHINE -> TimeMachine()
                            Tool.FIND -> FindPage()
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Guide() {
        val colors = MaterialTheme.colorScheme
        val pager = rememberPagerState { GUIDE.size }
        val scope = rememberCoroutineScope()
        ScrollableTabRow(pager.currentPage, edgePadding = 12.dp) {
            GUIDE.forEachIndexed { i, section ->
                Tab(
                    i == pager.currentPage,
                    { scope.launch { pager.animateScrollToPage(i) } },
                    text = { Text(section.title) },
                    icon = { Icon(section.picture, null) },
                )
            }
        }
        HorizontalPager(pager, Modifier.fillMaxSize()) { at ->
            val section = GUIDE[at]
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp)) {
                item {
                    // A small phone with the topic on its screen, then where to start
                    Row(
                        Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp)
                            .clip(RoundedCornerShape(24.dp)).background(colors.primaryContainer).padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Column(
                            Modifier.size(72.dp, 116.dp).clip(RoundedCornerShape(16.dp)).background(colors.onPrimaryContainer)
                                .padding(4.dp).clip(RoundedCornerShape(12.dp)).background(colors.surface).padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Box(Modifier.fillMaxWidth().height(20.dp).clip(RoundedCornerShape(6.dp)).background(colors.surfaceVariant))
                            Box(
                                Modifier.size(44.dp).clip(CircleShape).background(colors.primary.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center,
                            ) { Icon(section.picture, null, Modifier.size(30.dp), tint = colors.primary) }
                            Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(colors.surfaceVariant))
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(section.title, style = MaterialTheme.typography.titleLarge, color = colors.onPrimaryContainer)
                            Text(section.gesture, style = MaterialTheme.typography.bodyMedium, color = colors.onPrimaryContainer)
                        }
                    }
                }
                items(section.entries) { entry ->
                    ListItem(
                        { Text(entry.name) },
                        supportingContent = { Text(entry.how) },
                        leadingContent = {
                            Box(
                                Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(colors.surfaceVariant),
                                contentAlignment = Alignment.Center,
                            ) { Icon(entry.icon, null, tint = colors.primary) }
                        },
                    )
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
    private fun FindPage() {
        val scope = rememberCoroutineScope()
        var status by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            busy = true
            status = "Looking…"
            scope.launch {
                status = withIOContext {
                    runCatching {
                        val wanted = contentResolver.openInputStream(uri)?.use { PageHash.ofBytes(it.readBytes()) }
                            ?: return@runCatching "That picture is too plain to search for."
                        val root = Injekt.get<StorageManager>().getDownloadsDirectory()
                            ?: return@runCatching "There is no downloads folder."
                        var best: Triple<Int, String, Int>? = null
                        var looked = 0
                        fun walk(dir: UniFile, path: String) {
                            val files = dir.listFiles().orEmpty()
                            val images = files.filter { it.isFile && it.name?.substringAfterLast('.', "")?.lowercase() in setOf("jpg", "jpeg", "png", "webp") }
                            images.sortedBy { it.name }.forEachIndexed { n, file ->
                                val hash = runCatching { file.openInputStream().use { PageHash.ofBytes(it.readBytes()) } }.getOrNull() ?: return@forEachIndexed
                                looked++
                                val d = PageHash.distance(wanted, hash)
                                if (best == null || d < best!!.first) best = Triple(d, path, n + 1)
                            }
                            files.filter { it.isDirectory }.forEach { walk(it, path + "/" + it.name) }
                        }
                        walk(root, "")
                        val found = best ?: return@runCatching "There are no saved pages to search."
                        if (found.first <= 14) "Looks like ${found.second.trim('/').replace("/", " > ")}, page ${found.third}." else "None of the $looked saved pages looks like that."
                    }.getOrElse { "That did not work: ${it.message}" }
                }
                busy = false
            }
        }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Pick a screenshot of a whole page. It is looked for in your downloaded chapters, on this phone only. Chapters saved as CBZ are skipped.")
            Button(enabled = !busy, onClick = { pick.launch("image/*") }) { Text("Choose a screenshot") }
            if (status.isNotEmpty()) Text(status)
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

private class GuideEntry(val icon: ImageVector, val name: String, val how: String)
private class GuideSection(val title: String, val gesture: String, val picture: ImageVector, val entries: List<GuideEntry>)

private val GUIDE = Icons.Outlined.run {
    listOf(
        GuideSection(
            "While reading",
            "Long-press a page to open these",
            TouchApp,
            listOf(
                GuideEntry(Translate, "Translate", "Translate this page"),
                GuideEntry(ViewComfy, "Panel by panel", "Read panel by panel"),
                GuideEntry(ZoomIn, "Speech bubbles", "Zoom speech bubbles: tap one and it pops out; tap it again for the next"),
                GuideEntry(ZoomIn, "Book mode", "Reading mode settings, Page layout: two pages side by side, with a page turn"),
                GuideEntry(GridView, "All pages", "All pages of this chapter"),
                GuideEntry(RecordVoiceOver, "Read aloud", "Read aloud / stop"),
                GuideEntry(BookmarkBorder, "Bookmark", "Bookmark this page"),
                GuideEntry(FormatQuote, "Quote card", "Make a quote card"),
                GuideEntry(People, "Characters", "Who is in this?"),
                GuideEntry(Devices, "Other device", "Send this page to another device"),
                GuideEntry(Block, "Ad pages", "This is an ad: skip pages like it"),
                GuideEntry(Spellcheck, "Glossary", "Glossary for this series: your own words for names"),
                GuideEntry(MusicNote, "Reading music", "Reading music on / off"),
                GuideEntry(Watch, "Watch or headset", "Turn pages from a watch or headset on / off. A gamepad works too"),
                GuideEntry(Edit, "Chapter options", "Long-press a chapter > Edit: rename it, prefer its scanlator, skip first pages"),
                GuideEntry(Keyboard, "No duplicate chapters", "Filter > Scanlator > One copy of each chapter, or Settings > Library for every title"),
                GuideEntry(Keyboard, "For you", "Home shows picks from several of your sources, matched to your genres"),
                GuideEntry(Keyboard, "Charts", "Manga, manhwa and manhua on Home: trending, top rated, completed and more. Tap one to search your sources"),
                GuideEntry(Edit, "Sub-categories", "Name a category Parent/Child: Parent shows both"),
                GuideEntry(Edit, "Bookmark notes", "Page bookmarks > pencil"),
                GuideEntry(Edit, "Smaller downloads", "Settings > Downloads > Save pages as WebP"),
                GuideEntry(Contrast, "Old phones", "Settings > Advanced > Low-memory mode"),
                GuideEntry(Contrast, "E-reader mode", "Settings > Reader > E-reader mode"),
                GuideEntry(Keyboard, "Keyboard", "Space and Shift+Space scroll a long strip"),
            ),
        ),
        GuideSection(
            "Cleaner pages",
            "No menu hunting",
            AutoFixHigh,
            listOf(
                GuideEntry(AutoFixHigh, "Upscaler", "Reader settings > Custom filter > Sharpen blurry pages (Android 13+)"),
                GuideEntry(Swipe, "Hide a banner", "Rub side to side over it"),
                GuideEntry(Contrast, "Brightness", "Slide up or down the left edge. Turn on in Settings > Reader"),
            ),
        ),
        GuideSection(
            "Sources",
            "Find the best copy of a title",
            Search,
            listOf(
                GuideEntry(Balance, "Compare sources", "Long-press a page > Compare with other sources. See the same page side by side"),
                GuideEntry(ImageSearch, "Find a page", "Extras > Find a page from a screenshot. Pick a screenshot; it finds the downloaded chapter"),
                GuideEntry(Search, "Best source first", "Search a title: each result shows its chapter count and newest chapter"),
                GuideEntry(SwapHoriz, "Move source", "Title > menu > Migrate"),
            ),
        ),
        GuideSection(
            "Library care",
            "Pull down in Library to update",
            Refresh,
            listOf(
                GuideEntry(Balance, "Moves keep your place", "When a title moves to another source, pages are compared so read marks land on the right chapter"),
                GuideEntry(Image, "Covers", "Broken covers are fetched again during the update"),
                GuideEntry(Healing, "Scan and fix", "Failed titles are scanned. You approve each fix"),
                GuideEntry(Info, "Missing source", "Tap the line under the Library title bar"),
                GuideEntry(Build, "Fix one title", "Title > menu > Scan and fix this entry"),
                GuideEntry(Update, "Retry failed updates", "More > Library update errors > Retry"),
            ),
        ),
        GuideSection(
            "Library tools",
            "Library > the line under the title bar, or the Library menu > Tools",
            Build,
            listOf(
                GuideEntry(Healing, "Scan library", "Quick scan checks one title per source; Full checks every title. Nothing changes until you approve"),
                GuideEntry(Build, "Fix what was found", "Tick the moves you want, then fix. Read marks follow the move"),
                GuideEntry(Sync, "Track everything", "Links every title to your tracking services"),
                GuideEntry(PlaylistAdd, "Import from tracking", "Adds titles on your tracking lists that the library lacks"),
                GuideEntry(ContentCopy, "Find duplicates", "Same series twice, under any name or category. Keeps the one with a working source and the most chapters"),
                GuideEntry(History, "Log", "Everything the tools changed, in one list"),
                GuideEntry(Block, "Don't scan", "Leave a title out of scans; bring it back from the same page"),
            ),
        ),
        GuideSection(
            "Library extras",
            "Small choices that save time",
            PushPin,
            listOf(
                GuideEntry(PushPin, "Pin to top", "Long-press covers > Pin to top"),
                GuideEntry(Book, "Resume", "The button on a title shows the chapter it opens"),
                GuideEntry(Block, "Remove without asking", "Turn on in Settings > Browse, then long-press a title in a source"),
                GuideEntry(Search, "Search", "Matches from every category show together"),
                GuideEntry(VisibilityOff, "Incognito categories", "Settings > Security and privacy"),
                GuideEntry(Update, "Extensions", "Settings > Browse > Update extensions automatically"),
                GuideEntry(Book, "Volumes", "Settings > Tracking > Track volumes as volumes"),
            ),
        ),
        GuideSection(
            "Sync",
            "More > Settings > Data and storage > Sync",
            Sync,
            listOf(
                GuideEntry(CloudSync, "Phone and PC", "Cloudflare, WebDAV or Google Drive. Same details on every device"),
                GuideEntry(PlayCircle, "Continue", "Open the other device and carry on from the same page"),
            ),
        ),
        GuideSection(
            "Extras",
            "Everything on the previous screen",
            Star,
            listOf(
                GuideEntry(Timer, "I have a few minutes", "Titles whose next chapter fits your time"),
                GuideEntry(PlaylistAdd, "Binge queue", "Tick titles in order, then Continue the binge"),
                GuideEntry(Movie, "Where did the anime end?", "Type the anime to find where to start reading"),
                GuideEntry(CalendarMonth, "My year in manga", "What you read this year"),
                GuideEntry(Lock, "Private vault", "Hide titles behind a lock"),
                GuideEntry(Compress, "Smaller downloads", "Free up space"),
                GuideEntry(History, "Time machine", "Go back to an earlier library"),
            ),
        ),
    )
}
