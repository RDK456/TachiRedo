package app.tachiredo.desktop

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.background
import androidx.compose.runtime.getValue
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** The icon a button's words call for, so that every control carries one. */
private fun iconFor(text: String): ImageVector? {
    val t = text.lowercase()
    return when {
        "telegram" in t -> Icons.AutoMirrored.Rounded.Send
        "sign out" in t -> Icons.AutoMirrored.Rounded.Logout
        "sign-in" in t || "sign in" in t || t.startsWith("open") -> Icons.Rounded.Login
        "change file" in t -> Icons.Rounded.FolderOpen
        "sync" in t -> Icons.Rounded.Sync
        "search" in t -> Icons.Rounded.Search
        "try again" in t || "check again" in t || "refresh" in t -> Icons.Rounded.Refresh
        "update" in t -> Icons.Rounded.SystemUpdateAlt
        "scan" in t || "fix" in t -> Icons.Rounded.Build
        "log" in t -> Icons.Rounded.ReceiptLong
        "clear" in t -> Icons.Rounded.DeleteSweep
        "apply" in t -> Icons.Rounded.Check
        "close" in t -> Icons.Rounded.Close
        "previous" in t -> Icons.Rounded.ChevronLeft
        "next" in t -> Icons.Rounded.ChevronRight
        "save" in t -> Icons.Rounded.Bookmark
        "download" in t -> Icons.Rounded.Download
        "read" in t || "continue" in t || "start" in t -> Icons.Rounded.PlayArrow
        "track" in t -> Icons.Rounded.Timeline
        else -> null
    }
}

/** Button content: the icon for the words, then the words. */
@Composable
internal fun Label(text: String, icon: ImageVector? = iconFor(text)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (icon != null) Icon(icon, null, Modifier.size(18.dp))
        Text(text)
    }
}

/** A page or shelf heading with its icon. */
@Composable
internal fun Section(icon: ImageVector, title: String, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Box(Modifier.weight(1f))
        action?.invoke()
    }
}

/** A titled row of covers that scrolls sideways. */
@Composable
internal fun Shelf(icon: ImageVector, title: String, action: (@Composable () -> Unit)? = null, content: LazyListScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Section(icon, title, action)
        Covers(content)
    }
}

/** Covers side by side, with a scrollbar when they do not fit. */
@Composable
internal fun Covers(content: LazyListScope.() -> Unit) {
    val state = androidx.compose.foundation.lazy.rememberLazyListState()
    Column {
        LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(vertical = 4.dp), content = content)
        if (state.canScrollForward || state.canScrollBackward) {
            androidx.compose.foundation.HorizontalScrollbar(
                androidx.compose.foundation.rememberScrollbarAdapter(state),
                Modifier.fillMaxWidth().padding(top = 6.dp),
                style = androidx.compose.foundation.defaultScrollbarStyle().copy(
                    unhoverColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f),
                    hoverColor = MaterialTheme.colorScheme.primary,
                ),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Tip(text: String, content: @Composable () -> Unit) {
    TooltipArea(
        tooltip = {
            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, shadowElevation = 4.dp) {
                Text(text, Modifier.padding(horizontal = 10.dp, vertical = 6.dp), style = MaterialTheme.typography.bodySmall)
            }
        },
        content = content,
    )
}

/** The slim rail on the left: one icon and word for each place, the open one on a pill. */
@Composable
internal fun Rail(page: Page, go: (Page) -> Unit) {
    val places = listOf(
        Triple(Page.Home, Icons.Rounded.Home, "Home"),
        Triple(Page.Explore, Icons.Rounded.Explore, "Explore"),
        Triple(Page.Library, Icons.Rounded.LibraryBooks, "Library"),
        Triple(Page.Updates, Icons.Rounded.NewReleases, "Updates"),
        Triple(Page.History, Icons.Rounded.History, "History"),
        Triple(Page.Browse, Icons.Rounded.Search, "Browse"),
        Triple(Page.Downloads, Icons.Rounded.Download, "Downloads"),
        Triple(Page.Extras, Icons.Rounded.Widgets, "Extras"),
    )
    Column(
        Modifier.width(92.dp).fillMaxHeight().background(MaterialTheme.colorScheme.surfaceContainerLowest).padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Rounded.MenuBook, "TachiRedo", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(bottom = 14.dp).size(32.dp))
        places.forEach { (target, icon, name) -> RailItem(page == target, icon, name) { go(target) } }
        Box(Modifier.weight(1f))
        RailItem(page == Page.Settings, Icons.Rounded.Settings, "Settings") { go(Page.Settings) }
    }
}

@Composable
private fun RailItem(selected: Boolean, icon: ImageVector, name: String, onClick: () -> Unit) {
    Tip(name) {
        Column(
            Modifier.width(76.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                Modifier.width(56.dp).height(32.dp).clip(RoundedCornerShape(16.dp))
                    .background(if (selected) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent),
                Alignment.Center,
            ) {
                Icon(icon, name, tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                name,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The icon of a page heading. */
internal fun headingIcon(text: String): ImageVector = when {
    text.startsWith("Library") -> Icons.Rounded.LibraryBooks
    text.startsWith("Explore") -> Icons.Rounded.Explore
    text.startsWith("History") -> Icons.Rounded.History
    text.startsWith("Update") -> Icons.Rounded.NewReleases
    text.startsWith("Setting") -> Icons.Rounded.Settings
    text.startsWith("Source") || text.startsWith("Browse") -> Icons.Rounded.Search
    text.startsWith("Scan") -> Icons.Rounded.Build
    text.startsWith("Log") -> Icons.Rounded.ReceiptLong
    text.contains("Telegram") -> Icons.AutoMirrored.Rounded.Send
    text.startsWith("Continue") -> Icons.Rounded.PlayArrow
    else -> Icons.Rounded.AutoAwesome
}

/** A row that brightens and rises a little under the mouse, with the hand cursor: it says that it can be pressed. */
@Composable
internal fun Modifier.hoverRow(shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(14.dp)): Modifier {
    val source = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val tint by androidx.compose.animation.animateColorAsState(
        if (hovered) MaterialTheme.colorScheme.surfaceContainerHighest else androidx.compose.ui.graphics.Color.Transparent,
        androidx.compose.animation.core.tween(150),
    )
    val lift by androidx.compose.animation.core.animateFloatAsState(if (hovered) 1.012f else 1f, androidx.compose.animation.core.spring(stiffness = 600f))
    return this
        .graphicsLayer { scaleX = lift; scaleY = lift }
        .clip(shape)
        .background(tint)
        .hoverable(source)
        .pointerHoverIcon(androidx.compose.ui.input.pointer.PointerIcon.Hand)
}
