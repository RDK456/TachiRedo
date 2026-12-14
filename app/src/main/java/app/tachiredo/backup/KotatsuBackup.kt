package app.tachiredo.backup

import app.tachiredo.source.kotatsuId
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.backup.models.BackupCategory
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import eu.kanade.tachiyomi.data.backup.models.BackupSource
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import tachiyomi.data.MemoColumnAdapter
import java.io.InputStream
import java.util.zip.ZipInputStream

@Serializable
data class Mark(
    @SerialName("chapter_id") val chapterId: Long,
    val page: Int = 0,
    @SerialName("created_at") val createdAt: Long = 0,
)

/** Reading state Kotatsu keeps by chapter id, waiting until the chapter list is fetched. */
@Serializable
data class PendingProgress(
    val chapter: Long = 0,
    val page: Int = 0,
    val finished: Boolean = false,
    val readAt: Long = 0,
    val duration: Long = 0,
    val bookmarks: List<Mark> = emptyList(),
)

class KotatsuImport(val backup: Backup, val pending: Map<Pair<Long, String>, PendingProgress>)

/** Reads a Kotatsu / Kotatsu-Redo backup: a zip of json arrays. */
object KotatsuBackup {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    @Serializable
    private class Tag(val title: String = "")

    @Serializable
    private class Manga(
        val id: Long,
        val title: String,
        val url: String,
        @SerialName("public_url") val publicUrl: String = "",
        @SerialName("cover_url") val coverUrl: String? = null,
        @SerialName("large_cover_url") val largeCoverUrl: String? = null,
        val state: String? = null,
        val author: String? = null,
        val source: String,
        val tags: List<Tag> = emptyList(),
    )

    @Serializable
    private class Category(
        @SerialName("category_id") val id: Long,
        @SerialName("sort_key") val sortKey: Int = 0,
        val title: String,
    )

    @Serializable
    private class Favourite(
        @SerialName("category_id") val categoryId: Long,
        @SerialName("created_at") val createdAt: Long = 0,
        val manga: Manga,
    )

    @Serializable
    private class History(
        @SerialName("updated_at") val updatedAt: Long = 0,
        @SerialName("chapter_id") val chapterId: Long,
        val page: Int = 0,
        val percent: Float = -1f,
        val manga: Manga,
    )

    @Serializable
    private class Bookmarks(val manga: Manga, val bookmarks: List<Mark> = emptyList())

    @Serializable
    private class Stat(
        @SerialName("manga_id") val mangaId: Long,
        val duration: Long = 0,
    )

    fun read(input: InputStream): KotatsuImport {
        val entries = HashMap<String, String>()
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name.replace('\\', '/').substringAfterLast('/').removeSuffix(".json").lowercase()
                if (name in SECTIONS) entries[name] = zip.readBytes().decodeToString()
            }
        }
        require("favourites" in entries || "history" in entries) { "Not a Kotatsu backup" }

        fun <T> list(name: String, serializer: KSerializer<T>): List<T> =
            entries[name]?.let { json.decodeFromString(ListSerializer(serializer), it) }.orEmpty()

        val categories = list("categories", Category.serializer()).sortedBy { it.sortKey }
        val order = categories.mapIndexed { index, it -> it.id to index.toLong() }.toMap()
        val favourites = list("favourites", Favourite.serializer()).groupBy { it.manga.id }
        val history = list("history", History.serializer()).associateBy { it.manga.id }
        val bookmarks = list("bookmarks", Bookmarks.serializer()).associateBy { it.manga.id }
        val durations = list("statistics", Stat.serializer()).groupBy { it.mangaId }
            .mapValues { (_, stats) -> stats.sumOf { it.duration } }

        val manga = LinkedHashMap<Long, Manga>()
        favourites.forEach { (id, items) -> manga[id] = items.first().manga }
        history.forEach { (id, item) -> manga.getOrPut(id) { item.manga } }
        bookmarks.forEach { (id, item) -> manga.getOrPut(id) { item.manga } }

        val pending = HashMap<Pair<Long, String>, PendingProgress>()
        val entriesOut = manga.values.map { item ->
            val source = sourceId(item.source)
            val read = history[item.id]
            val marks = bookmarks[item.id]?.bookmarks.orEmpty()
            if (read != null || marks.isNotEmpty()) {
                pending[source to item.url] = PendingProgress(
                    chapter = read?.chapterId ?: 0,
                    page = read?.page ?: 0,
                    finished = (read?.percent ?: 0f) >= 0.99f,
                    readAt = read?.updatedAt ?: 0,
                    duration = durations[item.id] ?: 0,
                    bookmarks = marks,
                )
            }
            item.toBackup(source, favourites[item.id].orEmpty(), order)
        }

        return KotatsuImport(
            backup = Backup(
                backupManga = entriesOut,
                backupCategories = categories.mapIndexed { index, it ->
                    BackupCategory(name = it.title, order = index.toLong(), id = it.id)
                },
                backupSources = manga.values.map { it.source }.distinct()
                    .map { BackupSource(name = it, sourceId = sourceId(it)) },
            ),
            pending = pending,
        )
    }

    private val SECTIONS = setOf("categories", "favourites", "history", "bookmarks", "statistics")

    /** Kotatsu's own "Local" entries are the local source here; every other name is a parser. */
    private fun sourceId(name: String): Long = if (name == "LOCAL") 0L else kotatsuId(name)

    private fun Manga.toBackup(sourceId: Long, favourites: List<Favourite>, order: Map<Long, Long>) = BackupManga(
        source = sourceId,
        url = url,
        title = title,
        author = author,
        genre = tags.map { it.title }.filter { it.isNotEmpty() },
        status = when (state) {
            "ONGOING", "UPCOMING" -> SManga.ONGOING
            "FINISHED" -> SManga.COMPLETED
            "ABANDONED" -> SManga.CANCELLED
            "PAUSED" -> SManga.ON_HIATUS
            "RESTRICTED" -> SManga.LICENSED
            else -> SManga.UNKNOWN
        },
        thumbnailUrl = largeCoverUrl ?: coverUrl,
        favorite = favourites.isNotEmpty(),
        dateAdded = favourites.minOfOrNull { it.createdAt } ?: 0,
        categories = favourites.mapNotNull { order[it.categoryId] }.distinct(),
        initialized = false,
        memo = MemoColumnAdapter.encode(
            buildJsonObject {
                put("id", JsonPrimitive(id))
                put("publicUrl", JsonPrimitive(publicUrl))
            },
        ),
    )
}
