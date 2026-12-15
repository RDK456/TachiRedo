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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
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
        OptionToggle("Pure black background", "Saves power on OLED screens.", "amoled")
    }
}

@Composable
internal fun ReaderOptionsCard() {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        OptionChoice("Reader background", "readerbg", "black", listOf("black" to "Black", "gray" to "Dark gray", "white" to "White"))
        OptionToggle("Page counter", "Show \"3 / 20\" over the page.", "pagecount", "on")
        OptionToggle("Swap the tap sides", "Left tap goes forward and right tap goes back.", "tap_invert")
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
    }
}

@Composable
internal fun DeleteOptionCard() {
    OptionToggle("Delete a saved chapter after reading it", "Frees the space once the chapter is read.", "delete_after_read")
}
