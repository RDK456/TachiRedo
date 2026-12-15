package app.tachiredo.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Monitor
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.awt.GraphicsEnvironment
import java.io.File

/** True in a window too narrow for tab names (a vertical monitor, say). */
internal val LocalCompact = compositionLocalOf { false }

/** True when the window is taller than wide. */
internal val LocalPortrait = compositionLocalOf { false }

/** Which monitor the app opens on, and whether it opens full screen like a console. Kept in a small file. */
internal object Display {
    private val file get() = File(Store.dataDir(), "display.txt")
    private val saved = runCatching { file.readText().lines() }.getOrDefault(emptyList())

    var monitor by mutableStateOf(saved.getOrNull(0)?.toIntOrNull() ?: 0)
        private set
    var startFullscreen by mutableStateOf(saved.getOrNull(1) != "window")
        private set

    fun chooseMonitor(i: Int) { monitor = i; save() }
    fun chooseFullscreen(on: Boolean) { startFullscreen = on; save() }

    private fun save() = runCatching { file.parentFile.mkdirs(); file.writeText("$monitor\n${if (startFullscreen) "full" else "window"}") }

    fun screens() = runCatching { GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.toList() }.getOrDefault(emptyList())

    /** A screen's top-left corner, or null when that monitor is not connected any more. */
    fun origin(i: Int) = screens().getOrNull(i)?.defaultConfiguration?.bounds?.let { it.x + 40 to it.y + 40 }

    fun label(i: Int): String {
        val b = screens().getOrNull(i)?.defaultConfiguration?.bounds ?: return "Monitor ${i + 1}"
        return "Monitor ${i + 1}: ${b.width}×${b.height}" + if (b.height > b.width) " (vertical)" else ""
    }
}

@Composable
internal fun DisplayCard() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Heading("Display")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Open maximised")
                Text("The window fills the monitor but the taskbar stays. F11 switches.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(Display.startFullscreen, { Display.chooseFullscreen(it) })
        }
        val screens = Display.screens()
        if (screens.size > 1) {
            Text("Monitor to open on (used the next time the app starts)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                screens.indices.forEach { i ->
                    FilterChip(Display.monitor == i, { Display.chooseMonitor(i) }, { Text(Display.label(i)) }, leadingIcon = { androidx.compose.material3.Icon(Icons.Rounded.Monitor, null, Modifier.padding(0.dp)) })
                }
            }
        } else {
            Text("One monitor found. With two or more, you can choose which one the app opens on.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** "Clear" on Home: titles read before this moment leave the Continue reading list there. History keeps them. */
internal object HomeClear {
    private val file get() = File(Store.dataDir(), "homecleared.txt")
    var at by mutableStateOf(runCatching { file.readText().trim().toLong() }.getOrDefault(0L))
        private set

    fun now() { at = System.currentTimeMillis(); runCatching { file.parentFile.mkdirs(); file.writeText(at.toString()) } }
}
