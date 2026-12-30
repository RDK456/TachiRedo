package app.tachiredo.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/**
 * The extension engine: a Suwayomi-Server that this app downloads once, starts when it opens and stops when it closes,
 * so extensions work as a part of the app. It listens on this PC only. Another server can still be set in the panel.
 */
object Engine {
    enum class State { NOT_SET_UP, DOWNLOADING, STOPPED, STARTING, RUNNING, FAILED }

    /** The release this app was tested with, not the newest: the server's interface can change between releases. */
    private const val RELEASE = "v2.4.2373"
    const val DOWNLOAD_MB = 350
    private const val LOCAL = "http://127.0.0.1:4567"
    private val DEFAULT_REPOS = listOf(
        "https://raw.githubusercontent.com/keiyoushi/extensions/repo/index.pb",
        "https://raw.githubusercontent.com/mojuru/cursed-manga-repo/repo/index.pb",
        "https://raw.githubusercontent.com/suwayomi/tachiyomi-extension/repo/index.pb",
        "https://raw.githubusercontent.com/yuzono/manga-repo/repo/index.json",
    )

    /**
     * Puts back what should be there: the list as last set here, or else the defaults. The engine has lost its whole
     * list before, which left every extension without updates and none to install.
     */
    internal suspend fun addDefaultRepos() {
        val have = runCatching { Suwayomi.repos() }.getOrNull() ?: return
        val saved = Options["repos", "-"]
        val wanted = when {
            saved != "-" -> saved.split(' ').filter { it.isNotEmpty() }
            have.isEmpty() -> DEFAULT_REPOS
            // One the user deleted before the list was kept stays deleted
            else -> DEFAULT_REPOS.filter { it !in Options["default_repos", ""].split(' ') }
        }
        var added = false
        wanted.filter { it !in have && Suwayomi.protobufRepo(it) !in have }.forEach { url ->
            runCatching {
                Suwayomi.setRepos(Suwayomi.repos() + url)
                Options.set("default_repos", (Options["default_repos", ""].split(' ') + url).distinct().joinToString(" ").trim())
                added = true
            }
        }
        if (added) runCatching { Suwayomi.refreshExtensions() }
        if (saved == "-") runCatching { Suwayomi.repos() }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { Options.set("repos", it.joinToString(" ")) }
    }

    /** Where the server's files are, and where its data (extensions, database, log) is. Properties let a test use other folders. */
    val home: File get() = System.getProperty("tachiredo.engine")?.let(::File) ?: File(Store.dataDir(), "engine")
    private val data: File get() = System.getProperty("tachiredo.enginedata")?.let(::File) ?: File(Store.dataDir(), "engine-data")

    private fun installed() = File(home, "bin/Suwayomi-Server.jar").exists() && File(home, "jre/bin/java.exe").exists()

    var state by mutableStateOf(if (installed()) State.STOPPED else State.NOT_SET_UP)
        private set
    var progress by mutableStateOf(0f)
        private set
    var message by mutableStateOf("")
        private set

    private var process: Process? = null
    private val lock = Mutex()
    private val web = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()

    init {
        // The server must not outlive the app, however the app ends
        Runtime.getRuntime().addShutdownHook(Thread { stop() })
    }

    /** What the panel says about the engine. */
    val summary get() = when (state) {
        State.NOT_SET_UP -> "Not set up yet"
        State.DOWNLOADING -> "Downloading… ${(progress * 100).toInt()}%"
        State.STOPPED -> "Stopped"
        State.STARTING -> "Starting…"
        State.RUNNING -> "Running"
        State.FAILED -> message.ifEmpty { "Could not start" }
    }

    private fun reachable() = runCatching {
        web.newCall(Request.Builder().url("$LOCAL/api/v1/settings/about").build()).execute().use { it.isSuccessful }
    }.getOrDefault(false)

    /** The work runs here, not in the caller's scope, so leaving the screen can never stop a download or a start half way. */
    private val background = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Default)

    /** Downloads the server once (about [DOWNLOAD_MB] MB) and starts it. */
    suspend fun setUp() = background.async { doSetUp() }.await()

    private suspend fun doSetUp() {
        if (state == State.DOWNLOADING || installed()) return doStart()
        state = State.DOWNLOADING; progress = 0f; message = ""
        try {
            withContext(Dispatchers.IO) {
                val zip = File.createTempFile("engine", ".zip")
                try {
                    val url = "https://github.com/Suwayomi/Suwayomi-Server/releases/download/$RELEASE/Suwayomi-Server-$RELEASE-windows-x64.zip"
                    web.newCall(Request.Builder().url(url).build()).execute().use { r ->
                        check(r.isSuccessful) { "The download failed (${r.code})" }
                        val total = r.body.contentLength().coerceAtLeast(1)
                        r.body.byteStream().use { input ->
                            zip.outputStream().use { out ->
                                val buffer = ByteArray(1 shl 16)
                                var done = 0L
                                while (true) {
                                    val n = input.read(buffer)
                                    if (n < 0) break
                                    out.write(buffer, 0, n)
                                    done += n
                                    progress = done.toFloat() / total * 0.85f
                                }
                            }
                        }
                    }
                    unzip(zip, home)
                    progress = 1f
                } finally {
                    zip.delete()
                }
            }
            check(installed()) { "The download did not hold the engine" }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            state = State.FAILED; message = e.message ?: "The download failed"
            return
        }
        state = State.STOPPED
        doStart()
    }

    /** Starts the engine if it is set up, and waits until it answers. A server already answering on this PC is used as it is. */
    suspend fun start() = background.async { doStart() }.await()

    private suspend fun doStart() = lock.withLock {
        if (state == State.STARTING || state == State.RUNNING || state == State.DOWNLOADING) return@withLock
        if (!installed()) { state = State.NOT_SET_UP; return@withLock }
        state = State.STARTING; message = ""
        try {
            if (!withContext(Dispatchers.IO) { reachable() }) {
                withContext(Dispatchers.IO) { launch() }
                var waited = 0
                while (!withContext(Dispatchers.IO) { reachable() }) {
                    check(process?.isAlive == true) { "The engine stopped by itself; its log is in ${data.path}" }
                    check(waited++ < 90) { "The engine did not answer in three minutes" }
                    delay(2_000)
                }
            }
            state = State.RUNNING
            // Local use needs no login; the usual extension repository is there from the start
            if (Suwayomi.url == LOCAL || Suwayomi.url.isEmpty()) {
                runCatching { Suwayomi.upgradeRepos() }
                addDefaultRepos()
            }
            runCatching { Suwayomi.loadSources() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            stop(); state = State.FAILED; message = e.message ?: "Could not start"
        }
    }

    private fun launch() {
        data.mkdirs()
        val conf = File(data, "server.conf")
        // Local only, no window, no browser, no tray icon
        if (!conf.exists()) conf.writeText(
            "server.ip = \"127.0.0.1\"\nserver.port = 4567\nserver.webUIEnabled = false\n" +
                "server.initialOpenInBrowserEnabled = false\nserver.systemTrayEnabled = false\n",
        )
        // java.exe, not javaw: started from a window, Windows gives it a hidden console, which the server's browser
        // helpers share instead of each opening a black one. (conhost --headless exits at once when started this way.)
        process = ProcessBuilder(
            listOf(
                File(home, "jre/bin/java.exe").path,
                "-Dsuwayomi.tachidesk.config.server.rootDir=${data.path}",
                "-jar", File(home, "bin/Suwayomi-Server.jar").path,
            ),
        ).directory(home).redirectErrorStream(true).redirectOutput(File(data, "engine.log")).start()
    }

    fun stop() {
        process?.let { p -> p.descendants().forEach { it.destroy() }; p.destroy() }
        process = null
        if (state == State.RUNNING || state == State.STARTING) state = State.STOPPED
    }

    /** Unpacks the server's zip into [to], without its top folder; a name that would leave [to] stops it. */
    internal fun unzip(zip: File, to: File) {
        to.mkdirs()
        val root = to.canonicalFile
        ZipInputStream(zip.inputStream().buffered()).use { input ->
            var entry = input.nextEntry
            while (entry != null) {
                val name = if ('/' in entry.name) entry.name.substringAfter('/') else entry.name
                if (name.isNotEmpty()) {
                    val file = File(root, name).canonicalFile
                    require(file.path.startsWith(root.path + File.separator)) { "The download held an unsafe path" }
                    if (entry.isDirectory) file.mkdirs() else { file.parentFile.mkdirs(); file.outputStream().use { input.copyTo(it) } }
                }
                entry = input.nextEntry
            }
        }
    }
}
