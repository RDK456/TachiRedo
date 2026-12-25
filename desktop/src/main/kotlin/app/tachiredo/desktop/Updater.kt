package app.tachiredo.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okhttp3.Request
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import java.util.zip.Inflater

const val VERSION = "0.0.11-beta.1"

/** Where bytes of the release zip come from: the web, asking only for the parts wanted, or a file. */
interface ZipBytes {
    val size: Long
    fun read(offset: Long, length: Int): ByteArray
    /** Bytes taken so far, for showing progress. */
    val taken: Long
}

class FileBytes(private val file: File) : ZipBytes {
    override val size get() = file.length()
    override var taken = 0L
        private set

    override fun read(offset: Long, length: Int): ByteArray = RandomAccessFile(file, "r").use {
        val n = minOf(length.toLong(), size - offset).toInt()
        ByteArray(n).also { b -> it.seek(offset); it.readFully(b); taken += n }
    }
}

/** Needs a server that answers byte-range requests, which GitHub's release downloads do. */
class WebBytes(private val url: String, override val size: Long) : ZipBytes {
    override var taken = 0L
        private set

    override fun read(offset: Long, length: Int): ByteArray {
        val last = minOf(offset + length, size) - 1
        val request = Request.Builder().url(url).header("Range", "bytes=$offset-$last").build()
        Sources.httpClient.newCall(request).execute().use { r ->
            check(r.code == 206) { "The download server does not do partial downloads (${r.code})" }
            return r.body.bytes().also { taken += it.size }
        }
    }
}

class ZipEntryInfo(val name: String, val method: Int, val compressed: Long, val size: Long, val crc: Long, val offset: Long)

object ZipDelta {
    private fun le(b: ByteArray) = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)

    /** Every file in the zip, from its table of contents at the end. */
    fun entries(zip: ZipBytes): List<ZipEntryInfo> {
        val tail = zip.read(maxOf(0, zip.size - 66_000), 66_000.coerceAtMost(zip.size.toInt()))
        val at = (tail.size - 22 downTo 0).first { le(tail).getInt(it) == 0x06054b50 }
        val end = le(tail)
        val count = end.getShort(at + 10).toInt() and 0xffff
        val dirSize = end.getInt(at + 12).toLong() and 0xffffffffL
        val dirAt = end.getInt(at + 16).toLong() and 0xffffffffL
        check(count != 0xffff && dirAt != 0xffffffffL) { "A zip this large is not supported" }
        val dir = le(zip.read(dirAt, dirSize.toInt()))
        val out = ArrayList<ZipEntryInfo>(count)
        var p = 0
        repeat(count) {
            check(dir.getInt(p) == 0x02014b50) { "Damaged zip" }
            val nameLen = dir.getShort(p + 28).toInt() and 0xffff
            val extraLen = dir.getShort(p + 30).toInt() and 0xffff
            val commentLen = dir.getShort(p + 32).toInt() and 0xffff
            val name = ByteArray(nameLen).also { dir.position(p + 46); dir.get(it) }.toString(Charsets.UTF_8).replace('\\', '/')
            out += ZipEntryInfo(
                name, dir.getShort(p + 10).toInt(), dir.getInt(p + 20).toLong() and 0xffffffffL,
                dir.getInt(p + 24).toLong() and 0xffffffffL, dir.getInt(p + 16).toLong() and 0xffffffffL,
                dir.getInt(p + 42).toLong() and 0xffffffffL,
            )
            p += 46 + nameLen + extraLen + commentLen
        }
        return out.filter { !it.name.endsWith("/") }
    }

    fun crcOf(file: File): Long = CRC32().also { c -> file.inputStream().buffered().use { s -> val b = ByteArray(65536); while (true) { val n = s.read(b); if (n < 0) break; c.update(b, 0, n) } } }.value

    /** The files that differ from what is in [root], and the files in [root] that the zip no longer has. */
    fun plan(entries: List<ZipEntryInfo>, root: File, prefix: String = "TachiRedo/"): Pair<List<ZipEntryInfo>, List<String>> {
        fun rel(e: ZipEntryInfo) = e.name.removePrefix(prefix)
        val changed = entries.filter {
            val f = File(root, rel(it))
            !f.isFile || f.length() != it.size || crcOf(f) != it.crc
        }
        val kept = entries.mapTo(HashSet()) { rel(it) }
        val removed = listOf("app", "runtime").flatMap { dir ->
            File(root, dir).walkTopDown().filter { it.isFile }.map { it.relativeTo(root).path.replace('\\', '/') }.toList()
        }.filter { it !in kept }
        return changed to removed
    }

    /** Fetches one file out of the zip into [to], and checks it. */
    fun extract(zip: ZipBytes, e: ZipEntryInfo, to: File) {
        val head = zip.read(e.offset, 30 + 1024 + e.name.length)
        val b = le(head)
        val dataAt = 30 + (b.getShort(26).toInt() and 0xffff) + (b.getShort(28).toInt() and 0xffff)
        val packed = if (dataAt + e.compressed <= head.size) head.copyOfRange(dataAt, dataAt + e.compressed.toInt())
        else zip.read(e.offset + dataAt, e.compressed.toInt())
        val data = when (e.method) {
            0 -> packed
            8 -> ByteArray(e.size.toInt()).also {
                val inflater = Inflater(true)
                inflater.setInput(packed)
                var n = 0
                while (n < it.size) { val k = inflater.inflate(it, n, it.size - n); check(k > 0 || !inflater.needsInput()) { "Damaged file" }; n += k }
                inflater.end()
            }
            else -> error("Unsupported zip method ${e.method}")
        }
        check(CRC32().also { it.update(data) }.value == e.crc) { "${e.name} came through damaged" }
        to.parentFile.mkdirs()
        to.writeBytes(data)
    }
}

class Release(val tag: String, val zipUrl: String, val zipSize: Long)

/** Looks for a newer release, fetches only the files that changed, and swaps them in while the app is closed. */
object Updater {
    var available by mutableStateOf<Release?>(null)
        private set
    var status by mutableStateOf("")
        private set
    var busy by mutableStateOf(false)
        private set
    var beta by mutableStateOf(File(Store.dataDir(), "channel.txt").takeIf { it.exists() }?.readText()?.trim() != "stable")
        private set

    fun chooseBeta(on: Boolean) {
        beta = on
        File(Store.dataDir(), "channel.txt").also { it.parentFile.mkdirs() }.writeText(if (on) "beta" else "stable")
    }

    /** 0.0.1-beta.4 as numbers; a release without "beta" comes after all the betas of its number. */
    fun order(tag: String): List<Int> {
        val m = Regex("v?(\\d+)\\.(\\d+)\\.(\\d+)(?:-beta\\.(\\d+))?").find(tag) ?: return listOf(0, 0, 0, 0)
        return m.groupValues.drop(1).mapIndexed { i, s -> if (s.isEmpty() && i == 3) Int.MAX_VALUE else s.toIntOrNull() ?: 0 }
    }

    fun newer(a: String, b: String): Boolean {
        val x = order(a)
        val y = order(b)
        return x.indices.firstNotNullOfOrNull { (x[it] compareTo y[it]).takeIf { c -> c != 0 } }?.let { it > 0 } ?: false
    }

    /** The folder the app runs from when installed, or null when run from a build. */
    fun root(): File? = ProcessHandle.current().info().command().orElse(null)?.let(::File)
        ?.takeIf { it.name.equals("TachiRedo.exe", true) }?.parentFile

    suspend fun check() {
        busy = true
        status = "Checking"
        try {
            val body = withContext(Dispatchers.IO) {
                Sources.httpClient.newCall(Request.Builder().url("https://api.github.com/repos/RDK456/TachiRedo/releases?per_page=20").build())
                    .execute().use { check(it.isSuccessful) { "GitHub answered ${it.code}" }; it.body.string() }
            }
            val found = lenient.parseToJsonElement(body).jsonArray.map { it.jsonObject }
                .filter { beta || it["prerelease"].text() != "true" }
                .mapNotNull { r ->
                    val asset = r["assets"].list().map { it.jsonObject }.firstOrNull { it["name"].text()?.endsWith("-windows.zip") == true }
                    asset?.let { Release(r["tag_name"].text()!!, it["browser_download_url"].text()!!, it["size"].text()!!.toLong()) }
                }
            val best = found.fold(null as Release?) { top, r -> if (top == null || newer(r.tag, top.tag)) r else top }
            available = best?.takeIf { newer(it.tag, VERSION) }
            status = if (available == null) "You have the latest version ($VERSION)" else "${available!!.tag} is available"
        } catch (e: Exception) {
            status = "Could not check: ${e.message}"
        } finally {
            busy = false
        }
    }

    /** Downloads what changed, then closes the app, swaps the files in and starts it again. */
    suspend fun install(release: Release, exit: () -> Unit) {
        val root = root()
        if (root == null || !root.canWrite()) {
            status = "Updates install only in the installed app. Download the setup from the release page."
            return
        }
        busy = true
        try {
            status = "Working out what changed"
            val stage = File(Store.dataDir(), "update").also { it.deleteRecursively() }
            val files = File(stage, "files")
            withContext(Dispatchers.IO) {
                val zip = WebBytes(release.zipUrl, release.zipSize)
                val (changed, removed) = ZipDelta.plan(ZipDelta.entries(zip), root)
                // The list of files is read again here, but only once per update
                changed.forEachIndexed { i, e ->
                    status = "Downloading ${i + 1} of ${changed.size} changed files (${zip.taken / 1_048_576} MB so far)"
                    ZipDelta.extract(zip, e, File(files, e.name.removePrefix("TachiRedo/")))
                }
                files.mkdirs()
                File(stage, "removed.txt").writeText(removed.joinToString("\r\n") { it.replace('/', '\\') })
                val rootPath = root.absolutePath
                File(stage, "update.cmd").writeText(
                    """
                    @echo off
                    ping -n 3 127.0.0.1 >nul
                    robocopy "${files.absolutePath}" "$rootPath" /E /R:30 /W:1 /NFL /NDL /NJH /NJS >nul
                    for /f "usebackq delims=" %%f in ("${File(stage, "removed.txt").absolutePath}") do del /f /q "$rootPath\%%f"
                    start "" "$rootPath\TachiRedo.exe"
                    (goto) 2>nul & rmdir /s /q "${stage.absolutePath}"
                    """.trimIndent().replace("\n", "\r\n"),
                )
            }
            status = "Restarting"
            ProcessBuilder(quiet("cmd", "/c", File(stage, "update.cmd").absolutePath)).start()
            exit()
        } catch (e: Exception) {
            status = "Update failed: ${e.message}"
            busy = false
        }
    }
}
