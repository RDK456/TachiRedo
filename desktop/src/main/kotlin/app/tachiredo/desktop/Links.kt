package app.tachiredo.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/**
 * Sign-in pages send the browser back to a tachiyomi:// address, the one the phone app owns. Here this app takes that
 * address over for the signed-in Windows user: the browser opens it, Windows starts this app with it, and a launch that
 * finds another one running hands the address to that one and quits.
 */
object Links {
    private val portFile get() = File(Store.dataDir(), "instance.port")

    /** What the last link did, for the settings page. */
    var message by mutableStateOf<String?>(null)
        private set

    /** Counts links taken in, so that a page showing a tracker's state looks again. */
    var arrived by mutableStateOf(0)
        private set

    /** The address this launch was given, handled once the window is up. */
    var startedWith: String? = null

    /** The tracker a tachiyomi:// address belongs to, null for any other address. */
    fun route(url: String): Tracker? = when (url.removePrefix("tachiyomi://").substringBefore('?').substringBefore('#').trim('/')) {
        "anilist-auth" -> AniList
        "myanimelist-auth" -> MyAnimeList
        else -> null
    }

    /** The command Windows runs for such an address. */
    fun command(exe: String) = "\"$exe\" \"%1\""

    /** Hands [url] to a running copy; false when none answers. */
    fun send(url: String): Boolean = runCatching {
        val port = portFile.readText().trim().toInt()
        Socket(InetAddress.getLoopbackAddress(), port).use { it.getOutputStream().apply { write((url + "\n").toByteArray()); flush() } }
        true
    }.getOrDefault(false)

    /** Takes links from later launches. */
    fun listen() {
        val server = runCatching { ServerSocket(0, 8, InetAddress.getLoopbackAddress()) }.getOrNull() ?: return
        runCatching { portFile.parentFile.mkdirs(); portFile.writeText(server.localPort.toString()) }
        thread(isDaemon = true, name = "links") {
            while (true) {
                runCatching { server.accept().use { s -> s.getInputStream().bufferedReader().readLine()?.let(::handle) } }
            }
        }
    }

    fun handle(url: String) {
        val tracker = route(url) ?: return
        CoroutineScope(Dispatchers.IO).launch {
            message = runCatching { tracker.signIn(url); "Signed in to ${tracker.name}" }.getOrElse { "Sign-in to ${tracker.name} failed: ${it.message}" }
            arrived++
        }
    }

    private fun exe(): String? = ProcessHandle.current().info().command().orElse(null)?.takeIf { it.endsWith("TachiRedo.exe", ignoreCase = true) }

    private fun reg(vararg args: String) = ProcessBuilder(listOf("reg") + args).redirectErrorStream(true).start().let { p -> p.inputStream.readBytes(); p.waitFor() == 0 }

    /** Makes Windows open tachiyomi:// addresses with this app. Null when done, else why it could not be. */
    private fun register(): String? {
        val exe = exe() ?: return "One-click sign-in works in the installed app, not in a development run."
        val key = "HKCU\\Software\\Classes\\tachiyomi"
        val ok = reg("add", key, "/ve", "/d", "URL:Tachiyomi", "/f") &&
            reg("add", key, "/v", "URL Protocol", "/d", "", "/f") &&
            reg("add", "$key\\shell\\open\\command", "/ve", "/d", command(exe), "/f")
        return if (ok) null else "Windows would not let this app take over tachiyomi:// links."
    }

    /** Opens [tracker]'s sign-in page. The browser returns here by itself. Null when fine, else a message. */
    fun begin(tracker: Tracker): String? {
        register()?.let { return it }
        message = null
        return runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI(tracker.authUrl()!!)); null }.getOrElse { "Could not open the browser" }
    }
}
