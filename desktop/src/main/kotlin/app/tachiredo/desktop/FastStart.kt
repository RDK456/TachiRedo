package app.tachiredo.desktop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Java's class archive. Without it every start reads and checks some 9,000 classes from the jars again.
 * It only fits the exact jars it was made from, so each PC makes its own, once per version: a second copy of the app,
 * told to dump, writes it and ends without opening a window. A missing or old archive is ignored by Java.
 * shortcut: in a folder with a space in its path Java takes only its own classes from it, a smaller gain.
 * resources/common/classes.lst names the classes: java -Xshare:off -XX:DumpLoadedClassList=… on the built jars.
 */
internal object FastStart {
    /** What the archive was made from. */
    fun fingerprint(app: File) = app.listFiles { f -> f.extension == "jar" }.orEmpty().sortedBy { it.name }
        .joinToString("\n") { "${it.name} ${it.length()} ${it.lastModified()}" }

    private fun kill(p: Process) { p.descendants().forEach { it.destroyForcibly() }; p.destroyForcibly() }

    suspend fun prepare() = withContext(Dispatchers.IO) {
        val exe = File(Updater.root() ?: return@withContext, "TachiRedo.exe")
        val app = File(exe.parentFile, "app")
        val list = File(app, "resources/classes.lst")
        val archive = File(app, "app.jsa")
        val madeFrom = File(app, "app.jsa.txt")
        val now = fingerprint(app)
        if (!list.exists() || (archive.exists() && madeFrom.exists() && madeFrom.readText() == now)) return@withContext
        // The start itself comes first
        delay(30_000)
        val next = File(app, "app.jsa.tmp")
        runCatching {
            val p = ProcessBuilder(exe.path).apply {
                environment()["_JAVA_OPTIONS"] = "-Xshare:dump -XX:SharedClassListFile=\"$list\" -XX:SharedArchiveFile=\"$next\""
            }.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
            val stop = Thread { kill(p) }
            Runtime.getRuntime().addShutdownHook(stop)
            val done = p.waitFor(3, TimeUnit.MINUTES) && p.exitValue() == 0
            if (!done) kill(p)
            Runtime.getRuntime().removeShutdownHook(stop)
            if (done && next.exists()) {
                // Java writes it read-only, which would stop the installer from replacing the folder
                next.setWritable(true)
                archive.delete()
                if (next.renameTo(archive)) madeFrom.writeText(now)
            }
        }
        next.delete()
    }
}
