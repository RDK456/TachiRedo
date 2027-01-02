package app.tachiredo.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.encodeToByteArray
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

@Serializable
class DiscoverData(
    val series: List<Series>,
    val tags: Map<Int, String>,
    val growth: Map<Long, Double>,
    val updates: DiscoverUpdates,
    val date: String,
) {
    val byId by lazy { series.associateBy { it.id } }
}

@Serializable
data class DiscoverUpdates(
    val statuses: List<DiscoverChange> = emptyList(),
    val popularity: List<DiscoverChange> = emptyList(),
    val chapters: List<DiscoverChange> = emptyList(),
)

@Serializable
data class DiscoverChange(val id: Long, val date: String = "", val from: String = "", val to: String = "")

/** The same public catalogue the phone app reads, kept on disk; a newer one is fetched in the background once a day. */
@OptIn(ExperimentalSerializationApi::class)
object DiscoverRepository {
    private const val BASE = "https://raw.githubusercontent.com/zerodox9000-eng/manhwa_db/main/db/exports/frontend"
    private const val DAY_MS = 24 * 60 * 60 * 1000L

    @Serializable
    private class Manifest(val generatedAt: String = "", val datasets: Map<String, Dataset>)

    @Serializable
    private class Dataset(val chunks: List<Chunk>)

    @Serializable
    private class Chunk(val path: String, val sha256: String)

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }
    private val mutex = Mutex()

    @Volatile
    private var loaded: DiscoverData? = null

    private val later = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** @param refresh ask for a newer build first; the kept copy is used if that fails. */
    suspend fun load(refresh: Boolean): DiscoverData {
        if (!refresh) loaded?.let { return it }
        return mutex.withLock {
            withContext(Dispatchers.IO) {
                if (!refresh) loaded?.let { return@withContext it }
                val dir = File(Store.dataDir(), "discover").apply { mkdirs() }
                val kept = File(dir, "manifest.json")
                if (refresh || !kept.exists()) return@withContext update(dir).also { loaded = it }
                // Home does not wait for the web: an old copy is shown, and the next start finds the newer one
                if (System.currentTimeMillis() - kept.lastModified() > DAY_MS) {
                    later.launch {
                        delay(20_000)
                        mutex.withLock { runCatching { update(dir) } }
                    }
                }
                open(dir, kept.readText()).also { loaded = it }
            }
        }
    }

    private fun update(dir: File): DiscoverData {
        val kept = File(dir, "manifest.json")
        val text = runCatching { String(fetch("meta/data-manifest.json")) }
            .getOrElse { if (kept.exists()) kept.readText() else throw it }
        val data = open(dir, text)
        kept.writeText(text)
        val wanted = json.decodeFromString<Manifest>(text).datasets.values.flatMap { it.chunks }.mapTo(HashSet()) { it.sha256 }
        wanted += listOf(kept.name, ready(dir, text).name)
        dir.listFiles()?.filter { it.name !in wanted }?.forEach { it.delete() }
        return data
    }

    /** The number goes up when [DiscoverData] or [Series] changes. */
    private fun ready(dir: File, manifest: String) = File(dir, "ready-1-" + sha256(manifest.toByteArray()))

    /** The catalogue is some 64 MB of text, far too much to read at every start: what the screens use of it is kept in a small file. */
    private fun open(dir: File, manifest: String): DiscoverData {
        val ready = ready(dir, manifest)
        runCatching { ProtoBuf.decodeFromByteArray<DiscoverData>(ready.readBytes()) }.onSuccess { return it }
        return read(dir, json.decodeFromString<Manifest>(manifest)).also {
            // Without room for it the catalogue still shows, only slower
            runCatching {
                val next = File(dir, ready.name + ".tmp")
                next.writeBytes(ProtoBuf.encodeToByteArray(it))
                next.renameTo(ready)
            }
        }
    }

    private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun read(dir: File, manifest: Manifest): DiscoverData {
        fun texts(name: String) = manifest.datasets[name]?.chunks.orEmpty().map { chunk(dir, it) }
        val series = texts("catalog").flatMap { json.decodeFromString(ListSerializer(Series.serializer()), it) }
        val tags = texts("tags").flatMap { json.decodeFromString(MapSerializer(String.serializer(), Tag.serializer()), it).values }
        val growth = HashMap<Long, Double>()
        texts("weeklyHistory").forEach { text ->
            json.decodeFromString(MapSerializer(String.serializer(), ListSerializer(Observation.serializer())), text).forEach { (id, points) ->
                CatalogQuery.growth(points)?.let { growth[id.toLong()] = it }
            }
        }
        val updates = texts("updates").firstOrNull()?.let { json.decodeFromString<DiscoverUpdates>(it) } ?: DiscoverUpdates()
        return DiscoverData(series, tags.associate { it.id to it.name }, growth, updates, manifest.generatedAt.take(10))
    }

    private fun chunk(dir: File, chunk: Chunk): String {
        require(chunk.sha256.matches(Regex("[0-9a-f]{64}"))) { "Bad catalogue manifest" }
        val file = File(dir, chunk.sha256)
        if (!file.exists()) {
            val bytes = fetch(chunk.path)
            if (sha256(bytes) != chunk.sha256) throw IOException("Catalogue download is damaged")
            file.writeBytes(bytes)
        }
        val raw = file.inputStream().buffered()
        return (if (chunk.path.endsWith(".gz")) GZIPInputStream(raw) else raw).bufferedReader().use { it.readText() }
    }

    private fun fetch(path: String): ByteArray =
        Sources.httpClient.newCall(Request.Builder().url("$BASE/$path").build()).execute().use {
            if (!it.isSuccessful) throw IOException("Catalogue download failed (${it.code})")
            it.body.bytes()
        }
}

/** Saved series and feeds, in the same shape as the phone's export, so either app imports the other's. */
@Serializable
data class DiscoverLibrary(
    val saved: List<Long> = emptyList(),
    val feeds: List<Feed> = emptyList(),
    val hidden: List<Long> = emptyList(),
    val segments: Map<Long, Segment> = emptyMap(),
)

enum class Segment(val label: String) {
    PLANNED("Planned"),
    READING("Reading"),
    FINISHED("Finished"),
    DROPPED("Dropped"),
}

object DiscoverStore {
    private fun file() = File(Store.dataDir(), "discover.json")

    fun decode(text: String): DiscoverLibrary? = runCatching { Json.decodeFromString<DiscoverLibrary>(text) }.getOrNull()

    var library by mutableStateOf(runCatching { decode(file().readText()) }.getOrNull() ?: DiscoverLibrary())
        private set

    fun set(value: DiscoverLibrary) {
        library = value
        file().apply { parentFile.mkdirs() }.writeText(Json.encodeToString(value))
    }

    fun import(text: String): Boolean {
        val other = decode(text.trim()) ?: return false
        set(
            DiscoverLibrary(
                saved = (library.saved + other.saved).distinct(),
                feeds = (other.feeds + library.feeds).distinctBy { it.name },
                hidden = (library.hidden + other.hidden).distinct(),
                segments = other.segments + library.segments,
            ),
        )
        return true
    }
}

/** How another page sends the reader into Discover: at a feed, or at one series. */
object DiscoverNav {
    var feed by mutableStateOf<Feed?>(null)
    var series by mutableStateOf<Long?>(null)
}
