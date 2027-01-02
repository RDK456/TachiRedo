package app.tachiredo.discover

import android.content.Context
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

@Serializable
class Catalog(
    val series: List<Series>,
    val tags: Map<Int, String>,
    val growth: Map<Long, Double>,
    val updates: Updates,
    val date: String,
) {
    val byId by lazy { series.associateBy { it.id } }
}

@Serializable
data class Updates(
    val statuses: List<Change> = emptyList(),
    val popularity: List<Change> = emptyList(),
    val chapters: List<Change> = emptyList(),
)

@Serializable
data class Change(val id: Long, val date: String = "", val from: String = "", val to: String = "")

/**
 * The public catalogue Aeon (github.com/zerodox9000-eng/manhwa_db) publishes: downloaded once, kept on the device,
 * fetched again when a newer build appears.
 */
@OptIn(ExperimentalSerializationApi::class)
object DiscoverRepository {

    private const val BASE = "https://raw.githubusercontent.com/zerodox9000-eng/manhwa_db/main/db/exports/frontend"

    @Serializable
    private class Manifest(val generatedAt: String = "", val datasets: Map<String, Dataset>)

    @Serializable
    private class Dataset(val chunks: List<Chunk>)

    @Serializable
    private class Chunk(val path: String, val sha256: String)

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        // total_chapters comes as a number or a string
        isLenient = true
    }

    private val mutex = Mutex()

    /** A newer build is a download of some 15 MB, so not every day on a phone. */
    private const val WEEK_MS = 7 * 24 * 60 * 60 * 1000L

    @Volatile
    private var loaded: Catalog? = null

    private fun dir(context: Context) = File(context.filesDir, "discover")

    fun isDownloaded(context: Context) = File(dir(context), "manifest.json").exists()

    private val later = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** @param refresh ask for a newer build first; the kept copy is used if that fails. */
    suspend fun load(context: Context, refresh: Boolean = false): Catalog {
        if (!refresh) loaded?.let { return it }
        return mutex.withLock {
            withContext(Dispatchers.IO) {
                if (!refresh) loaded?.let { return@withContext it }
                val dir = dir(context).apply { mkdirs() }
                val kept = File(dir, "manifest.json")
                if (refresh || !kept.exists()) return@withContext update(dir).also { loaded = it }
                // Home does not wait for the web: an old copy is shown, and the next start finds the newer one
                if (System.currentTimeMillis() - kept.lastModified() > WEEK_MS) {
                    later.launch {
                        delay(20_000)
                        mutex.withLock { runCatching { update(dir) } }
                    }
                }
                open(dir, kept.readText()).also { loaded = it }
            }
        }
    }

    private suspend fun update(dir: File): Catalog {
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

    /** The number goes up when [Catalog] or [Series] changes. */
    private fun ready(dir: File, manifest: String) = File(dir, "ready-1-" + sha256(manifest.toByteArray()))

    /** The catalogue is some 64 MB of text, far too much to read at every start: what the screens use of it is kept in a small file. */
    private suspend fun open(dir: File, manifest: String): Catalog {
        val ready = ready(dir, manifest)
        runCatching { ProtoBuf.decodeFromByteArray<Catalog>(ready.readBytes()) }.onSuccess { return it }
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

    private suspend fun read(dir: File, manifest: Manifest): Catalog = coroutineScope {
        suspend fun texts(name: String) = manifest.datasets[name]?.chunks.orEmpty().map { chunk(dir, it) }

        // The two big parts are parsed side by side
        val series = async {
            texts("catalog").flatMap { json.decodeFromString(ListSerializer(Series.serializer()), it) }
        }
        val tags = texts("tags").flatMap {
            json.decodeFromString(MapSerializer(String.serializer(), Tag.serializer()), it).values
        }
        val history = MapSerializer(String.serializer(), ListSerializer(Observation.serializer()))
        val growth = HashMap<Long, Double>()
        texts("weeklyHistory").forEach { text ->
            json.decodeFromString(history, text).forEach { (id, points) ->
                CatalogQuery.growth(points)?.let { growth[id.toLong()] = it }
            }
        }
        val updates = texts("updates").firstOrNull()?.let { json.decodeFromString<Updates>(it) } ?: Updates()
        Catalog(series.await(), tags.associate { it.id to it.name }, growth, updates, manifest.generatedAt.take(10))
    }

    private suspend fun chunk(dir: File, chunk: Chunk): String {
        require(chunk.sha256.matches(Regex("[0-9a-f]{64}"))) { "Bad catalogue manifest" }
        val file = File(dir, chunk.sha256)
        if (!file.exists()) {
            val bytes = fetch(chunk.path)
            if (sha256(bytes) != chunk.sha256) throw IOException("Catalogue download is damaged")
            file.writeBytes(bytes)
        }
        val raw = file.inputStream().buffered()
        val gzip = chunk.path.endsWith(".gz")
        return (if (gzip) GZIPInputStream(raw) else raw).bufferedReader().use { it.readText() }
    }

    private suspend fun fetch(path: String): ByteArray =
        Injekt.get<NetworkHelper>().client.newCall(GET("$BASE/$path")).awaitSuccess().use { it.body.bytes() }
}
