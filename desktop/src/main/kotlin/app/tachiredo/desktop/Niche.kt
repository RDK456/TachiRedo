package app.tachiredo.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.nio.file.Files
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip

/** One line of text on a page and where it is, in the picture's pixels. */
internal data class TextLine(val x: Int, val y: Int, val w: Int, val h: Int, val text: String)

internal fun parseLines(output: String): List<TextLine> = output.lines().mapNotNull { row ->
    val p = row.split('\t', limit = 5)
    if (p.size != 5) return@mapNotNull null
    TextLine(p[0].toIntOrNull() ?: return@mapNotNull null, p[1].toIntOrNull() ?: return@mapNotNull null, p[2].toIntOrNull() ?: return@mapNotNull null, p[3].toIntOrNull() ?: return@mapNotNull null, p[4])
}

/** Lines that sit under one another are one bubble's worth of text. */
internal fun blocks(lines: List<TextLine>): List<TextLine> {
    val out = mutableListOf<TextLine>()
    for (line in lines.sortedBy { it.y }) {
        val i = out.indexOfLast { it.x < line.x + line.w && line.x < it.x + it.w && line.y - (it.y + it.h) in -line.h..(line.h * 3 / 4) }
        if (i < 0) out += line
        else {
            val b = out[i]
            val left = minOf(b.x, line.x)
            out[i] = TextLine(left, b.y, maxOf(b.x + b.w, line.x + line.w) - left, maxOf(b.y + b.h, line.y + line.h) - b.y, b.text + " " + line.text)
        }
    }
    return out
}

private fun linesOn(png: ByteArray): List<TextLine> {
    val dir = Files.createTempDirectory("tachiredo-lines").toFile()
    try {
        File(dir, "page.png").writeBytes(png)
        val script = """
            param([string]${'$'}dir)
            ${'$'}null = [Windows.Media.Ocr.OcrEngine,Windows.Foundation,ContentType=WindowsRuntime]
            ${'$'}null = [Windows.Storage.StorageFile,Windows.Storage,ContentType=WindowsRuntime]
            ${'$'}null = [Windows.Graphics.Imaging.BitmapDecoder,Windows.Graphics,ContentType=WindowsRuntime]
            Add-Type -AssemblyName System.Runtime.WindowsRuntime
            ${'$'}as = ([System.WindowsRuntimeSystemExtensions].GetMethods() | ? { ${'$'}_.Name -eq 'AsTask' -and ${'$'}_.GetParameters().Count -eq 1 -and ${'$'}_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
            function Wait-Op(${'$'}op, [type]${'$'}t) { ${'$'}task = ${'$'}as.MakeGenericMethod(${'$'}t).Invoke(${'$'}null, @(${'$'}op)); ${'$'}task.Wait(); ${'$'}task.Result }
            ${'$'}engine = [Windows.Media.Ocr.OcrEngine]::TryCreateFromUserProfileLanguages()
            ${'$'}file = Wait-Op ([Windows.Storage.StorageFile]::GetFileFromPathAsync((Join-Path ${'$'}dir 'page.png'))) ([Windows.Storage.StorageFile])
            ${'$'}stream = Wait-Op (${'$'}file.OpenAsync('Read')) ([Windows.Storage.Streams.IRandomAccessStream])
            ${'$'}dec = Wait-Op ([Windows.Graphics.Imaging.BitmapDecoder]::CreateAsync(${'$'}stream)) ([Windows.Graphics.Imaging.BitmapDecoder])
            ${'$'}bmp = Wait-Op (${'$'}dec.GetSoftwareBitmapAsync()) ([Windows.Graphics.Imaging.SoftwareBitmap])
            ${'$'}res = Wait-Op (${'$'}engine.RecognizeAsync(${'$'}bmp)) ([Windows.Media.Ocr.OcrResult])
            ${'$'}rows = foreach (${'$'}line in ${'$'}res.Lines) {
                ${'$'}r = ${'$'}line.Words | % { ${'$'}_.BoundingRect }
                ${'$'}x = (${'$'}r | % { ${'$'}_.X } | measure -Minimum).Minimum
                ${'$'}y = (${'$'}r | % { ${'$'}_.Y } | measure -Minimum).Minimum
                ${'$'}x2 = (${'$'}r | % { ${'$'}_.X + ${'$'}_.Width } | measure -Maximum).Maximum
                ${'$'}y2 = (${'$'}r | % { ${'$'}_.Y + ${'$'}_.Height } | measure -Maximum).Maximum
                "{0}`t{1}`t{2}`t{3}`t{4}" -f [int]${'$'}x, [int]${'$'}y, [int](${'$'}x2 - ${'$'}x), [int](${'$'}y2 - ${'$'}y), ${'$'}line.Text
            }
            [IO.File]::WriteAllText((Join-Path ${'$'}dir 'lines.txt'), (${'$'}rows -join "`n"))
        """.trimIndent()
        val ps = File(dir, "lines.ps1").apply { writeText(script) }
        val process = ProcessBuilder(quiet("powershell", "-WindowStyle", "Hidden", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", ps.path, dir.path))
            .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        if (!process.waitFor(2, java.util.concurrent.TimeUnit.MINUTES)) process.destroyForcibly()
        return parseLines(File(dir, "lines.txt").takeIf { it.exists() }?.readText() ?: error("Windows could not read this page"))
    } finally {
        dir.deleteRecursively()
    }
}

/** The page with its text replaced by English where it stands. Opened with O in the reader. */
@Composable
internal fun InPlaceTranslation(url: String?, entry: Entry, source: String, close: () -> Unit) {
    var agreed by remember { mutableStateOf(Options["translate_in_place", "off"] == "on") }
    val state by produceState<Result<Pair<ImageBitmap, List<TextLine>>>?>(null, url, agreed) {
        value = null
        if (url != null && agreed) value = withContext(Dispatchers.IO) {
            runCatching {
                val image = org.jetbrains.skia.Image.makeFromEncoded(Ocr.bytesOf(url, source))
                val png = image.encodeToData(EncodedImageFormat.PNG)!!.bytes
                val glossary = Options["glossary:${entry.key}", ""]
                image.toComposeImageBitmap() to blocks(linesOn(png)).filter { it.text.length > 1 }.map { it.copy(text = Glossary.apply(Ocr.translate(it.text), glossary)) }
            }
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val now = state
        when {
            !agreed -> Column(Modifier.align(Alignment.Center), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Translating sends the words on the page to Google Translate. The picture stays on this PC.", color = Color.White)
                Button({ Options.set("translate_in_place", "on"); agreed = true }) { Text("Translate") }
            }
            now == null -> Text("Reading and translating the page…", Modifier.align(Alignment.Center), color = Color.White)
            now.isFailure -> Text("That did not work: ${now.exceptionOrNull()?.message}", Modifier.align(Alignment.Center), color = Color.White)
            else -> {
                val (bitmap, found) = now.getOrThrow()
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val density = LocalDensity.current
                    val scale = with(density) { minOf(maxWidth.toPx() / bitmap.width, maxHeight.toPx() / bitmap.height) }
                    val left = with(density) { (maxWidth.toPx() - bitmap.width * scale) / 2 }
                    val top = with(density) { (maxHeight.toPx() - bitmap.height * scale) / 2 }
                    Image(bitmap, "Page", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    found.forEach { b ->
                        with(density) {
                            Box(
                                Modifier.offset((left + b.x * scale).toDp(), (top + b.y * scale).toDp())
                                    .size((b.w * scale).toDp().coerceAtLeast(70.dp), (b.h * scale).toDp().coerceAtLeast(26.dp))
                                    .background(Color.White, RoundedCornerShape(8.dp)).padding(3.dp).verticalScroll(rememberScrollState()),
                            ) { Text(b.text, color = Color.Black, fontSize = 12.sp, lineHeight = 14.sp) }
                        }
                    }
                }
                if (found.isEmpty()) Text("No text was found on this page", Modifier.align(Alignment.BottomCenter).padding(16.dp), color = Color.White)
            }
        }
        TextButton(close, Modifier.align(Alignment.TopEnd).padding(12.dp)) { Text("Close") }
    }
}

/** Reading music, switched with N. */
internal object Music {
    private var clip: Clip? = null
    private var scene: Mood.Scene? = null
    var on by mutableStateOf(false)
        private set

    fun toggle() { on = !on; if (!on) stop() }

    fun stop() {
        clip?.close()
        clip = null
        scene = null
    }

    suspend fun page(url: String?, source: String) {
        if (!on || url == null) return
        withContext(Dispatchers.IO) {
            val next = runCatching {
                val image = readPicture(Ocr.bytesOf(url, source))
                var sum = 0L
                var n = 0
                for (y in 0 until image.height step 17) for (x in 0 until image.width step 17) {
                    val c = image.getRGB(x, y)
                    sum += ((c shr 16 and 255) + (c shr 8 and 255) + (c and 255)) / 3
                    n++
                }
                Mood.of((sum / n.coerceAtLeast(1)).toInt())
            }.getOrDefault(Mood.Scene.CALM)
            synchronized(this@Music) {
                if (!on || (next == scene && clip != null)) return@synchronized
                runCatching {
                    stop()
                    val samples = Mood.samples(next)
                    val bytes = ByteArray(samples.size * 2)
                    samples.forEachIndexed { i, s -> bytes[i * 2] = s.toInt().toByte(); bytes[i * 2 + 1] = (s.toInt() shr 8).toByte() }
                    clip = AudioSystem.getClip().apply {
                        open(AudioFormat(Mood.RATE.toFloat(), 16, 1, true, false), bytes, 0, bytes.size)
                        loop(Clip.LOOP_CONTINUOUSLY)
                    }
                    scene = next
                }
            }
        }
    }
}

/** The same chapter from another group or another source, next to this one. Opened with V in the reader. */
@Composable
internal fun OtherVersion(library: List<Entry>, entry: Entry, chapter: org.koitharu.kotatsu.parsers.model.MangaChapter, here: String?, index: Int, close: () -> Unit) {
    var pick by remember { mutableStateOf(0) }
    val versions by produceState<Result<List<org.koitharu.kotatsu.parsers.model.MangaChapter>>?>(null, chapter.url) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val own = runCatching { details(entry).chapters.orEmpty() }.getOrDefault(emptyList())
                val elsewhere = Doctor.alternatives(entry, Doctor.targetsFor(library)).flatMap { (manga, _) ->
                    manga.chapters.orEmpty().filter { it.number == chapter.number }.take(2)
                }
                (own + elsewhere).filter { it.number == chapter.number && it.url != chapter.url }
            }
        }
    }
    val other = versions?.getOrNull()?.getOrNull(pick)
    val theirs by produceState<String?>(null, other?.url, index) {
        value = null
        if (other != null) value = withContext(Dispatchers.IO) {
            runCatching {
                val source = Sources.named(other.source.name)
                if (source == null) Suwayomi.pages(other).let { it.getOrNull(index.coerceAtMost(it.lastIndex))?.url }
                else Sources.parser(source).let { p -> p.getPages(other).let { pages -> pages.getOrNull(index.coerceAtMost(pages.lastIndex))?.let { p.getPageUrl(it) } } }
            }.getOrNull()
        }
    }
    Column(Modifier.fillMaxSize().background(Color.Black).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val list = versions
            Text(
                when {
                    list == null -> "Looking for other versions of this chapter…"
                    list.isFailure -> "That did not work: ${list.exceptionOrNull()?.message}"
                    other == null -> "No other group or source has this chapter"
                    else -> "${chapter.scanlator ?: "This version"}   vs   " + listOfNotNull(Sources.named(other.source.name)?.title ?: Suwayomi.label(other.source.name).ifEmpty { null }, other.scanlator ?: other.branch).joinToString(" · ").ifEmpty { "Other version" }
                },
                Modifier.weight(1f), color = Color.White,
            )
            val count = list?.getOrNull()?.size ?: 0
            if (count > 1) OutlinedButton({ pick = (pick + 1) % count }) { Text("Next version (${pick + 1}/$count)") }
            TextButton(close) { Text("Close") }
        }
        if (other != null) Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            here?.let { Picture(it, chapter.source.name, Modifier.weight(1f).fillMaxSize()) }
            theirs?.let { Picture(it, other.source.name, Modifier.weight(1f).fillMaxSize()) }
        }
    }
}

/** Which saved page a screenshot on the clipboard is from. */
internal object FindPage {
    fun fromClipboard(store: Store): String {
        val clipboard = java.awt.Toolkit.getDefaultToolkit().systemClipboard
        if (!clipboard.isDataFlavorAvailable(java.awt.datatransfer.DataFlavor.imageFlavor)) return "Copy a screenshot of the page first (Win + Shift + S)."
        val raw = clipboard.getData(java.awt.datatransfer.DataFlavor.imageFlavor) as java.awt.Image
        val image = java.awt.image.BufferedImage(raw.getWidth(null), raw.getHeight(null), java.awt.image.BufferedImage.TYPE_INT_RGB)
        image.createGraphics().apply { drawImage(raw, 0, 0, null); dispose() }
        val wanted = AdPages.hash(image) ?: return "That picture is too plain to search for."
        var best: Triple<Int, Entry, Int>? = null
        var looked = 0
        store.entries.forEach { entry ->
            val title = File(Store.dataDir(), "downloads/${Downloads.safe(entry.source)}/${Downloads.safe(entry.url)}")
            title.listFiles().orEmpty().filter { File(it, "done").exists() }.forEach { chapter ->
                chapter.listFiles { f -> f.name != "done" }.orEmpty().sortedBy { it.name }.forEachIndexed { n, file ->
                    val hash = runCatching { AdPages.hash(readPicture(file.readBytes())) }.getOrNull() ?: return@forEachIndexed
                    looked++
                    val d = PageHash.distance(wanted, hash)
                    if (best == null || d < best!!.first) best = Triple(d, entry, n + 1)
                }
            }
        }
        val found = best ?: return "There are no saved pages to search."
        return if (found.first <= 14) "Looks like ${found.second.title}, page ${found.third} of a saved chapter." else "None of the $looked saved pages looks like that."
    }
}

@Composable
internal fun FindPageTool(store: Store) {
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Text("Take a screenshot of a whole page (Win + Shift + S), then press the button. It is looked for in your saved chapters, on this PC only.")
    Button(enabled = !busy, onClick = {
        busy = true
        status = "Looking…"
        scope.launch {
            status = withContext(Dispatchers.IO) { runCatching { FindPage.fromClipboard(store) }.getOrElse { "That did not work: ${it.message}" } }
            busy = false
        }
    }) { Text("Find the screenshot on my clipboard") }
    if (status.isNotEmpty()) Text(status)
}
