package app.tachiredo.desktop

import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.File
import java.util.concurrent.ArrayBlockingQueue

/**
 * Many sites now send their covers and pages as AVIF, which the picture library cannot draw. Windows can decode it with its own
 * image codecs, so a few PowerShell helpers turn each AVIF into a PNG before it is drawn. Anywhere else the picture is left as it came.
 */
internal object Avif {
    private val windows = System.getProperty("os.name").orEmpty().startsWith("Windows", ignoreCase = true)

    // § stands for the dollar sign, so the script reads cleanly inside a Kotlin string
    private val script = (
        "Add-Type -AssemblyName PresentationCore; " +
            "while(§l=[Console]::In.ReadLine()){ try{ §a=§l.Split('|'); " +
            "§d=[System.Windows.Media.Imaging.BitmapDecoder]::Create([uri]§a[0],'None','OnLoad'); " +
            "§e=New-Object System.Windows.Media.Imaging.PngBitmapEncoder; §e.Frames.Add(§d.Frames[0]); " +
            "§f=[IO.File]::Create(§a[1]); §e.Save(§f); §f.Close(); [Console]::Out.WriteLine('ok') }catch{ [Console]::Out.WriteLine('fail') } }"
        ).replace('§', '$')

    private class Worker {
        val process: Process = ProcessBuilder("powershell", "-WindowStyle", "Hidden", "-NoProfile", "-NonInteractive", "-Command", script).redirectErrorStream(true).start()
        private val input = process.outputStream.bufferedWriter()
        private val output = process.inputStream.bufferedReader()
        fun convert(from: File, to: File): Boolean {
            input.write("${from.path}|${to.path}\n"); input.flush()
            return output.readLine() == "ok"
        }
    }

    private val idle = ArrayBlockingQueue<Worker>(3)
    private var made = 0

    init { Runtime.getRuntime().addShutdownHook(Thread { idle.forEach { it.process.destroy() } }) }

    private fun take(): Worker = idle.poll() ?: synchronized(this) { if (made < 3) { made++; Worker() } else null } ?: idle.take()

    /** The PNG for [avif], or null when this PC cannot decode it. */
    fun toPng(avif: ByteArray): ByteArray? {
        if (!windows) return null
        val from = File.createTempFile("cover", ".avif"); val to = File.createTempFile("cover", ".png")
        var worker: Worker? = null
        return try {
            from.writeBytes(avif)
            worker = take()
            if (worker.convert(from, to) && to.length() > 0) to.readBytes() else null
        } catch (e: Exception) {
            worker?.process?.destroy(); worker = null; synchronized(this) { made-- }
            null
        } finally {
            worker?.let { idle.offer(it) }
            from.delete(); to.delete()
        }
    }

    val interceptor = Interceptor { chain ->
        val response = chain.proceed(chain.request())
        val body = response.body
        val avif = body.contentType()?.subtype.equals("avif", true) || chain.request().url.encodedPath.endsWith(".avif", true)
        if (!response.isSuccessful || !avif) return@Interceptor response
        val bytes = body.bytes()
        val png = toPng(bytes)
        if (png == null) response.newBuilder().body(bytes.toResponseBody(body.contentType())).build()
        else response.newBuilder().body(png.toResponseBody("image/png".toMediaType())).header("Content-Type", "image/png").removeHeader("Content-Length").build()
    }
}
