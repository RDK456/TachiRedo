package app.tachiredo.desktop

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File
import java.nio.file.Files

/** Text in pictures, read by the text recognition that is part of Windows. */
internal object Ocr {
    // Takes a folder of PNG files and leaves a .txt beside each one
    private val script = """
        param([string]${'$'}dir)
        ${'$'}null = [Windows.Media.Ocr.OcrEngine,Windows.Foundation,ContentType=WindowsRuntime]
        ${'$'}null = [Windows.Storage.StorageFile,Windows.Storage,ContentType=WindowsRuntime]
        ${'$'}null = [Windows.Graphics.Imaging.BitmapDecoder,Windows.Graphics,ContentType=WindowsRuntime]
        Add-Type -AssemblyName System.Runtime.WindowsRuntime
        ${'$'}as = ([System.WindowsRuntimeSystemExtensions].GetMethods() | ? { ${'$'}_.Name -eq 'AsTask' -and ${'$'}_.GetParameters().Count -eq 1 -and ${'$'}_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
        function Wait-Op(${'$'}op, [type]${'$'}t) { ${'$'}task = ${'$'}as.MakeGenericMethod(${'$'}t).Invoke(${'$'}null, @(${'$'}op)); ${'$'}task.Wait(); ${'$'}task.Result }
        ${'$'}engine = [Windows.Media.Ocr.OcrEngine]::TryCreateFromUserProfileLanguages()
        foreach (${'$'}f in Get-ChildItem -LiteralPath ${'$'}dir -Filter *.png) {
            ${'$'}text = ''
            try {
                ${'$'}file = Wait-Op ([Windows.Storage.StorageFile]::GetFileFromPathAsync(${'$'}f.FullName)) ([Windows.Storage.StorageFile])
                ${'$'}stream = Wait-Op (${'$'}file.OpenAsync('Read')) ([Windows.Storage.Streams.IRandomAccessStream])
                ${'$'}dec = Wait-Op ([Windows.Graphics.Imaging.BitmapDecoder]::CreateAsync(${'$'}stream)) ([Windows.Graphics.Imaging.BitmapDecoder])
                ${'$'}bmp = Wait-Op (${'$'}dec.GetSoftwareBitmapAsync()) ([Windows.Graphics.Imaging.SoftwareBitmap])
                ${'$'}res = Wait-Op (${'$'}engine.RecognizeAsync(${'$'}bmp)) ([Windows.Media.Ocr.OcrResult])
                ${'$'}text = (${'$'}res.Lines | % { ${'$'}_.Text }) -join "`n"
                ${'$'}stream.Dispose()
            } catch {}
            [IO.File]::WriteAllText([IO.Path]::ChangeExtension(${'$'}f.FullName, 'txt'), ${'$'}text)
        }
    """.trimIndent()

    /** The text on each of [pictures], in order; a picture that cannot be read gives an empty string. */
    fun read(pictures: List<ByteArray>): List<String> {
        val dir = Files.createTempDirectory("tachiredo-ocr").toFile()
        try {
            pictures.forEachIndexed { i, bytes ->
                runCatching {
                    val png = Image.makeFromEncoded(bytes).encodeToData(EncodedImageFormat.PNG)!!.bytes
                    File(dir, "%04d.png".format(i)).writeBytes(png)
                }
            }
            val ps = File(dir, "ocr.ps1").apply { writeText(script) }
            val process = ProcessBuilder(quiet("powershell", "-WindowStyle", "Hidden", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", ps.path, dir.path))
                .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
            if (!process.waitFor(10, java.util.concurrent.TimeUnit.MINUTES)) process.destroyForcibly()
            return pictures.indices.map { i -> runCatching { File(dir, "%04d.txt".format(i)).readText() }.getOrDefault("") }
        } finally {
            dir.deleteRecursively()
        }
    }

    fun bytesOf(url: String, source: String): ByteArray = when {
        url.startsWith("http") -> Sources.httpClient.newCall(Request.Builder().url(url).header(SOURCE_HEADER, source).build()).execute().use {
            check(it.isSuccessful) { "The page did not load (${it.code})" }
            it.body.bytes()
        }
        url.startsWith("file:") -> File(java.net.URI(url)).readBytes()
        else -> File(url).readBytes()
    }

    fun translate(text: String): String {
        val url = "https://translate.googleapis.com/translate_a/single".toHttpUrl().newBuilder()
            .addQueryParameter("client", "gtx").addQueryParameter("sl", "auto").addQueryParameter("tl", "en")
            .addQueryParameter("dt", "t").addQueryParameter("q", text.take(1500)).build()
        return Sources.httpClient.newCall(Request.Builder().url(url).build()).execute().use {
            check(it.isSuccessful) { "The translator answered ${it.code}" }
            translated(it.body.string())
        }
    }

    fun translated(answer: String): String =
        Json.parseToJsonElement(answer).jsonArray[0].jsonArray.joinToString("") { it.jsonArray[0].jsonPrimitive.content }
}

/** The text on the page that is open. Reading it stays on this PC; it is sent away only by the Translate button. */
@Composable
internal fun PageText(url: String?, entry: Entry, source: String, close: () -> Unit) {
    val scope = rememberCoroutineScope()
    var glossary by remember { mutableStateOf(Options["glossary:${entry.key}", ""]) }
    var english by remember(url) { mutableStateOf<String?>(null) }
    val text by produceState<Result<String>?>(null, url) {
        if (url != null) value = withContext(Dispatchers.IO) { runCatching { Ocr.read(listOf(Ocr.bytesOf(url, source))).single() } }
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Text on this page") },
        confirmButton = { TextButton(close) { Text("Close") } },
        dismissButton = {
            val found = text?.getOrNull()
            if (!found.isNullOrBlank()) TextButton({
                english = "Translating…"
                scope.launch { english = withContext(Dispatchers.IO) { runCatching { Glossary.apply(Ocr.translate(found), glossary) }.getOrElse { "Failed: ${it.message}" } } }
            }) { Text("Translate to English (sends the text to Google)") }
        },
        text = {
            SelectionContainer {
                Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    val now = text
                    when {
                        now == null -> Text("Reading the page…")
                        now.isFailure -> Text(now.exceptionOrNull()?.message ?: "Could not read the page")
                        now.getOrThrow().isBlank() -> Text("No text was found. Japanese or Korean pages need that language added in Windows Settings.")
                        else -> Text(now.getOrThrow())
                    }
                    english?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                    OutlinedTextField(
                        glossary, { glossary = it; Options.set("glossary:${entry.key}", it) },
                        Modifier.fillMaxWidth(), minLines = 2,
                        label = { Text("Glossary for this series") }, placeholder = { Text("Name as translated = name as you want it") },
                    )
                }
            }
        },
    )
}

/** The words inside saved chapters. A chapter is read once, its text is kept, and searches look in that. */
internal object DialogueIndex {
    private val folder get() = File(Store.dataDir(), "dialogue")
    private fun fileFor(entry: Entry, url: String) = File(folder, Integer.toHexString((entry.key + "|" + url).hashCode()) + ".txt")

    class Found(val entry: Entry, val page: Int, val line: String)

    /** Pages of [pages] (text per page) that contain [query], with the line that does. */
    fun match(pages: List<String>, query: String): List<Pair<Int, String>> = pages.mapIndexedNotNull { i, text ->
        val flat = text.replace('\n', ' ')
        val at = flat.indexOf(query, ignoreCase = true)
        if (at < 0) null else i + 1 to flat.substring((at - 40).coerceAtLeast(0), (at + query.length + 40).coerceAtMost(flat.length))
    }

    fun search(store: Store, query: String, progress: (String) -> Unit): List<Found> {
        folder.mkdirs()
        val out = mutableListOf<Found>()
        store.entries.forEach { entry ->
            val urls = (entry.read + listOfNotNull(entry.lastChapter)).distinct()
            urls.forEach chapter@{ url ->
                val chapter = org.koitharu.kotatsu.parsers.model.MangaChapter(0, null, 0f, 0, url, null, 0, null, ServerMangaSource(entry.source))
                val files = runCatching { Downloads.files(entry, chapter) }.getOrNull() ?: return@chapter
                val kept = fileFor(entry, url)
                if (!kept.exists()) {
                    progress("Reading ${entry.title}…")
                    kept.writeText(Ocr.read(files.map { Ocr.bytesOf(it, entry.source) }).joinToString("\u000C"))
                }
                match(kept.readText().split('\u000C'), query).forEach { (page, line) -> out += Found(entry, page, line) }
            }
        }
        return out
    }
}

@Composable
internal fun DialogueSearch(store: Store) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf(emptyList<DialogueIndex.Found>()) }
    var busy by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(query, { query = it }, placeholder = { Text("Search words inside saved pages") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedButton(enabled = !busy && query.length >= 2, onClick = {
                busy = true
                status = "Searching…"
                scope.launch {
                    val found = withContext(Dispatchers.IO) { runCatching { DialogueIndex.search(store, query.trim()) { status = it } } }
                    results = found.getOrDefault(emptyList())
                    status = found.exceptionOrNull()?.message ?: if (results.isEmpty()) "Not found in saved chapters you have opened." else null
                    busy = false
                }
            }) { Text("Search") }
        }
        status?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        results.take(30).forEach {
            Text("${it.entry.title}, page ${it.page}: …${it.line}…", Modifier.fillMaxWidth().padding(vertical = 4.dp), style = MaterialTheme.typography.bodySmall)
        }
    }
}
