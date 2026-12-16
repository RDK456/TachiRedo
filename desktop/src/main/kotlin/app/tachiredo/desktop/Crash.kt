package app.tachiredo.desktop

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.io.File
import java.net.URLEncoder

internal object Crash {
    private val file get() = File(Store.dataDir(), "crash.txt")

    fun watch() {
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                file.parentFile.mkdirs()
                file.writeText(clean("TachiRedo PC ${System.getProperty("os.name")}\n" + error.stackTraceToString(), System.getProperty("user.home")))
            }
            before?.uncaughtException(thread, error) ?: error.printStackTrace()
        }
    }

    /** Short enough for a web address, and without the name of the Windows account. */
    fun clean(text: String, home: String) = text.replace(home, "~").replace(home.replace('\\', '/'), "~").take(4000)

    fun last(): String? = runCatching { file.readText() }.getOrNull()
    fun clear() { file.delete() }

    fun report(text: String) {
        val body = URLEncoder.encode("What I was doing:\n\n```\n$text\n```", "UTF-8")
        java.awt.Desktop.getDesktop().browse(java.net.URI("https://github.com/RDK456/TachiRedo/issues/new?title=PC%20crash&body=$body"))
    }
}

/** After a crash, the next start shows what happened. Nothing is sent: the button opens a draft issue in the browser. */
@Composable
internal fun CrashNotice() {
    var text by remember { mutableStateOf(Crash.last()) }
    val crash = text ?: return
    fun done() { Crash.clear(); text = null }
    AlertDialog(
        onDismissRequest = ::done,
        title = { Text("TachiRedo closed unexpectedly last time") },
        text = { Text(crash, Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodySmall) },
        confirmButton = { Button({ runCatching { Crash.report(crash) }; done() }) { Text("Report on GitHub") } },
        dismissButton = { TextButton(::done) { Text("Dismiss") } },
    )
}

/** One press sets up the extension engine, for libraries with titles from phone-only sources. */
@Composable
internal fun EngineSetUp() {
    val scope = rememberCoroutineScope()
    when (Engine.state) {
        Engine.State.NOT_SET_UP, Engine.State.FAILED -> OutlinedButton({ scope.launch { runCatching { Engine.setUp() } } }) { Text("Set up extensions (one-time download)") }
        Engine.State.DOWNLOADING, Engine.State.STARTING -> Text(Engine.summary, style = MaterialTheme.typography.bodySmall)
        else -> {}
    }
}
