package app.tachiredo.desktop

import androidx.compose.material.icons.rounded.Block
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

private class GuideItem(val icon: ImageVector, val name: String, val how: String)
private class Topic(val title: String, val icon: ImageVector, val intro: String, val items: List<GuideItem>)

private val TOPICS = Icons.Rounded.run {
    listOf(
        Topic("Reading", MenuBook, "Open a chapter, then press the key.", listOf(
            GuideItem(FindInPage, "Go to page", "G"),
            GuideItem(Undo, "Undo a jump", "Ctrl + Z"),
            GuideItem(Book, "Two pages", "D"),
            GuideItem(ZoomIn, "Magnifier", "M"),
            GuideItem(GridView, "All pages", "P"),
            GuideItem(ChatBubble, "Speech bubbles", "B, then click a bubble to pop it out. Click it or press Space for the next"),
            GuideItem(SwipeVertical, "Auto-scroll", "A, then + or - for speed"),
            GuideItem(MusicNote, "Reading music", "N"),
            GuideItem(FormatQuote, "Quote card", "Q"),
            GuideItem(Block, "Ad page", "X skips pages like it"),
            GuideItem(Devices, "Other device", "L copies a link to this page"),
        )),
        Topic("Translate and enhance", Translate, "For raw or blurry pages.", listOf(
            GuideItem(Translate, "Translate the page", "T in the reader"),
            GuideItem(Subtitles, "English over the page", "O in the reader"),
            GuideItem(AutoFixHigh, "Sharpen blurry pages", "Settings > Reader"),
        )),
        Topic("Sources", Balance, "Find the best copy of a title.", listOf(
            GuideItem(Compare, "Compare sources", "V in the reader: same page, side by side"),
            GuideItem(Search, "Search anything", "Ctrl + K"),
            GuideItem(Extension, "Extensions", "Settings > Browse > Extensions"),
            GuideItem(SwapHoriz, "Source stopped working", "The title offers another source"),
        )),
        Topic("Library", LibraryBooks, "Keep titles working.", listOf(
            GuideItem(Healing, "Scan and fix", "Library > Scan and fix. Quick checks one title per source, Full checks all. You approve each fix. A near-name match is left unticked"),
            GuideItem(Block, "Don't scan", "Leave a title out of scans; bring it back under Excluded from scans"),
            GuideItem(ContentCopy, "Find duplicates", "Scan and fix > Find duplicates. Same series under any name or category; keeps the one with a working source and the most chapters"),
            GuideItem(History, "Log", "Scan and fix > Log of fixes and tracking"),
            GuideItem(Sync, "Track everything", "Settings > Scan, fix and track library"),
            GuideItem(Build, "Fix one title", "Title page > Scan and fix this title"),
            GuideItem(Refresh, "Update library", "Library > Update library"),
            GuideItem(CalendarMonth, "Coming up", "When followed titles are due"),
            GuideItem(Download, "Downloads", "Title page > download chapters"),
            GuideItem(Compress, "Save pages as WebP", "Settings > Downloads > Speed: smaller downloads"),
            GuideItem(LibraryBooks, "Sub-categories", "Name a category Parent/Child: Parent shows both"),
            GuideItem(AutoAwesome, "Continuous chapters", "Vertical scroll: the next chapter follows on. The loop button turns it off"),
            GuideItem(AutoAwesome, "Book mode", "Two facing pages with a page turn. Book button or D; the arrows button stretches them across the window"),
            GuideItem(AutoAwesome, "Charts", "Home: manga, manhwa and manhua by trending, top rated, completed and more. Click one to search"),
            GuideItem(AutoAwesome, "Recommended for you", "Home mixes picks from several sources"),
            GuideItem(Delete, "Start over", "Settings > Data and storage > Remove all titles from this PC"),
        )),
        Topic("Sync and backup", Sync, "Same library on phone and PC.", listOf(
            GuideItem(CloudSync, "Set up sync", "Settings > Data and storage > Sync. Same details on every device"),
            GuideItem(PlayCircle, "Continue", "Open the other device and carry on from the same page"),
            GuideItem(QrCode, "Pair a phone", "Settings > Sync > pairing code"),
            GuideItem(Save, "Backup", "Settings > Data and storage > Backup"),
            GuideItem(History, "Time machine", "Extras > Time machine"),
        )),
        Topic("Extras", AutoAwesome, "Everything in the list on the left.", listOf(
            GuideItem(Timer, "I have a few minutes", "Titles you are in the middle of"),
            GuideItem(PlaylistPlay, "Binge queue", "Line up titles to read one after another"),
            GuideItem(People, "Who is in this?", "Characters of any title"),
            GuideItem(Movie, "Where did the anime end?", "Where to start reading"),
            GuideItem(CalendarMonth, "My year in manga", "What you read this year"),
            GuideItem(Lock, "Private vault", "Hide titles behind a PIN"),
            GuideItem(Compress, "Smaller downloads", "Free up space"),
            GuideItem(ImageSearch, "Find a page", "Paste a screenshot to find which page it is"),
        )),
        Topic("App", Palette, "Make it yours.", listOf(
            GuideItem(Palette, "Themes", "Settings > Appearance"),
            GuideItem(Lock, "App lock", "Settings > Security"),
            GuideItem(Keyboard, "All shortcuts", "F1"),
            GuideItem(Mouse, "Cover menu", "Right-click any cover"),
            GuideItem(SystemUpdateAlt, "Updates", "The app tells you when a new version is out"),
        )),
    )
}

/** How to use what TachiRedo adds, one page per topic. */
@Composable
internal fun Guide() {
    var at by remember { mutableStateOf(0) }
    val topic = TOPICS[at]
    val colors = MaterialTheme.colorScheme
    ScrollableTabRow(at, edgePadding = 0.dp) {
        TOPICS.forEachIndexed { i, t -> Tab(i == at, { at = i }, text = { Text(t.title) }, icon = { Icon(t.icon, null) }) }
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(colors.primaryContainer).padding(20.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // A small window with the topic on its screen
        Column(
            Modifier.size(150.dp, 100.dp).clip(RoundedCornerShape(14.dp)).background(colors.surface).padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(colors.surfaceVariant))
            Box(Modifier.size(50.dp).clip(CircleShape).background(colors.primary.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                Icon(topic.icon, null, Modifier.size(32.dp), tint = colors.primary)
            }
            Box(Modifier.width(70.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(colors.surfaceVariant))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(topic.title, style = MaterialTheme.typography.headlineSmall, color = colors.onPrimaryContainer)
            Text(topic.intro, color = colors.onPrimaryContainer)
        }
        OutlinedButton({ at-- }, enabled = at > 0) { Text("Back") }
        OutlinedButton({ at++ }, enabled = at < TOPICS.lastIndex) { Text("Next") }
    }
    LazyVerticalGrid(
        GridCells.Adaptive(300.dp), Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(topic.items) { item ->
            Row(
                Modifier.clip(RoundedCornerShape(18.dp)).background(colors.surfaceVariant.copy(alpha = 0.5f)).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(colors.surface), contentAlignment = Alignment.Center) {
                    Icon(item.icon, null, tint = colors.primary)
                }
                Column {
                    Text(item.name, style = MaterialTheme.typography.titleSmall)
                    Text(item.how, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}
