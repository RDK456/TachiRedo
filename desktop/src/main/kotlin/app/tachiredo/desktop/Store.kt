@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package app.tachiredo.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import kotlinx.serialization.protobuf.ProtoNumber
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaChapter
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.GZIPInputStream

@Serializable
data class Entry(
    val source: String,
    val url: String,
    val title: String,
    val cover: String? = null,
    val publicUrl: String = "",
    val saved: Boolean = false,
    val read: Set<String> = emptySet(),
    val lastChapter: String? = null,
    val lastReadAt: Long = 0,
    /** From the phone's file: its category names and tracker entries. Shown here, changed on the phone. */
    val categories: Set<String> = emptySet(),
    val tracks: List<Track> = emptyList(),
    val genres: Set<String> = emptySet(),
    /** Replaced by another source here: kept only so that the phone's file does not bring it back. */
    val moved: Boolean = false,
    /** Tracker name to the id of this title there, for the ones set up on this PC. */
    val tracked: Map<String, Long> = emptyMap(),
    /** Chapter addresses starred here, and a note of the reader's own. Kept on this PC only. */
    val bookmarks: Set<String> = emptySet(),
    val notes: String = "",
    /** Chapters marked unread here and not yet taken to the phone: the phone's file says read, this side says otherwise. */
    val unread: Set<String> = emptySet(),
    /** Bookmarks taken off here, and a title taken out of the library here: told to the phone once, then forgotten. */
    val unmarked: Set<String> = emptySet(),
    val removed: Boolean = false,
    /** Where in [lastChapter] the reading stopped, counted from 0. */
    val page: Int = 0,
    /** What the phone's file says about the title, for sorting and filtering the library. Null until a sync brings it. */
    val info: PhoneInfo? = null,
    /**
     * What the sync file said last time: the chapters it had as read, with their versions, and when the title was put in
     * the library. Unread and removed on another device can only be told apart from "not sent yet" against this.
     */
    val synced: Map<String, Long> = emptyMap(),
    val syncedFav: Long? = null,
) {
    val key get() = "$source|$url"
}

@Serializable
data class PhoneInfo(
    val chapters: Int = 0,
    val bookmarked: Boolean = false,
    val completed: Boolean = false,
    val added: Long = 0,
    val updated: Long = 0,
    val latest: Long = 0,
    val fetched: Long = 0,
)

/** Keeps how many chapters the source has now, for the unread number on the cover. */
internal fun Store.counted(entry: Entry, chapters: Int) {
    val now = get(entry)
    if (chapters > 0 && now.saved && now.info?.chapters != chapters) put(now.copy(info = (now.info ?: PhoneInfo()).copy(chapters = chapters)))
}

/** One entry per title: a sync can bring a title in under its phone source, and it is moved onto the same key later. */
internal fun List<Entry>.merged(): List<Entry> = groupBy { it.key }.values.map { same ->
    same.reduce { a, b ->
        val (new, old) = if (b.lastReadAt > a.lastReadAt) b to a else a to b
        val unread = a.unread + b.unread
        new.copy(
            cover = new.cover ?: old.cover,
            info = new.info ?: old.info,
            saved = a.saved || b.saved,
            moved = a.moved && b.moved,
            removed = a.removed && b.removed,
            read = a.read + b.read - unread,
            unread = unread,
            categories = a.categories + b.categories,
            genres = a.genres + b.genres,
            tracks = new.tracks.ifEmpty { old.tracks },
            tracked = old.tracked + new.tracked,
            bookmarks = a.bookmarks + b.bookmarks,
            unmarked = a.unmarked + b.unmarked,
            notes = new.notes.ifEmpty { old.notes },
            synced = old.synced + new.synced,
            syncedFav = new.syncedFav ?: old.syncedFav,
        )
    }
}

@Serializable
data class Track(
    val tracker: String,
    val title: String,
    val progress: Float,
    val total: Int,
    val score: Float,
    val status: String,
    val url: String,
)

private val trackers = mapOf(
    1 to "MyAnimeList", 2 to "AniList", 3 to "Kitsu", 4 to "Shikimori", 5 to "Bangumi", 7 to "MangaUpdates",
    60 to "MangaDex", 101 to "ComicK", 102 to "MangaBaka", 103 to "Hardcover",
)
private val statuses = mapOf(1 to "Reading", 2 to "Completed", 3 to "On hold", 4 to "Dropped", 5 to "Plan to read", 6 to "Rereading")

fun Manga.toEntry() = Entry(source.name, url, title, coverUrl, publicUrl)

/**
 * Chapters by language or group, English first and then the fullest; each list oldest first. A list whose numbers
 * start over (by volume, say) is left as the site gave it.
 */
fun inReadingOrder(chapters: List<MangaChapter>): List<Pair<String?, List<MangaChapter>>> =
    chapters.groupBy { it.branch }.toList()
        .sortedWith(
            compareByDescending<Pair<String?, List<MangaChapter>>> { it.first?.startsWith("English") == true }
                .thenByDescending { it.second.size },
        )
        .map { (branch, list) ->
            val numbered = list.map { it.number }.distinct().size == list.size
            branch to if (numbered) list.sortedBy { it.number } else endAtLatest(list) { it.number.toDouble() }
        }

/**
 * The chapters of [own] and, for the numbers it lacks, those of the other groups: one of each number. A list in one
 * language is filled from that language only.
 */
fun mixGroups(own: List<MangaChapter>, branches: List<Pair<String?, List<MangaChapter>>>): List<MangaChapter> {
    val english = own.firstOrNull()?.branch?.startsWith("English") == true
    val others = branches.filter { !english || it.first?.startsWith("English") == true }.flatMap { it.second }
    return withoutDuplicates((own + others.filter { it.number > 0f }).distinctBy { it.url })
        .sortedBy { it.number }
}

/** Older chapters a source lists after its newest go before it, so that reading ends at the newest. */
fun <T> endAtLatest(list: List<T>, number: (T) -> Double): List<T> {
    val at = list.indices.maxByOrNull { number(list[it]) } ?: return list
    val latest = number(list[at])
    val (late, rest) = list.drop(at + 1).partition { number(it) > 0 && latest - number(it) in 0.001..3.0 }
    return if (late.isEmpty()) list else list.take(at) + late.sortedBy(number) + list[at] + rest
}

// region the phone's sync file: only the parts read here, the rest is skipped over and never written back

@Serializable
data class SyncBackup(
    @ProtoNumber(1) val manga: List<SyncManga> = emptyList(),
    @ProtoNumber(2) val categories: List<SyncCategory> = emptyList(),
)

@Serializable
data class SyncCategory(@ProtoNumber(1) val name: String = "", @ProtoNumber(2) val order: Long = 0)

@Serializable
data class SyncTrack(
    @ProtoNumber(1) val syncId: Int = 0,
    @ProtoNumber(4) val url: String = "",
    @ProtoNumber(5) val title: String = "",
    @ProtoNumber(6) val progress: Float = 0f,
    @ProtoNumber(7) val total: Int = 0,
    @ProtoNumber(8) val score: Float = 0f,
    @ProtoNumber(9) val status: Int = 0,
)

@Serializable
data class SyncManga(
    @ProtoNumber(1) val source: Long,
    @ProtoNumber(2) val url: String,
    @ProtoNumber(3) val title: String = "",
    @ProtoNumber(7) val genres: List<String> = emptyList(),
    @ProtoNumber(8) val status: Int = 0,
    @ProtoNumber(9) val cover: String? = null,
    @ProtoNumber(13) val dateAdded: Long = 0,
    @ProtoNumber(106) val modified: Long = 0,
    @ProtoNumber(16) val chapters: List<SyncChapter> = emptyList(),
    @ProtoNumber(17) val categories: List<Long> = emptyList(),
    @ProtoNumber(18) val tracking: List<SyncTrack> = emptyList(),
    @ProtoNumber(100) val favorite: Boolean = true,
    @ProtoNumber(104) val history: List<SyncHistory> = emptyList(),
    @ProtoNumber(107) val favoriteModifiedAt: Long = 0,
)

@Serializable
data class SyncHistory(
    @ProtoNumber(1) val url: String,
    @ProtoNumber(2) val lastRead: Long = 0,
)

@Serializable
data class SyncChapter(
    @ProtoNumber(1) val url: String,
    @ProtoNumber(2) val name: String = "",
    @ProtoNumber(4) val read: Boolean = false,
    @ProtoNumber(5) val bookmark: Boolean = false,
    @ProtoNumber(6) val lastPage: Long = 0,
    @ProtoNumber(7) val dateFetch: Long = 0,
    @ProtoNumber(8) val dateUpload: Long = 0,
    @ProtoNumber(12) val version: Long = 0,
)

// endregion

/** [entries] after taking in a sync or backup file, and how many titles belong to sources this app lacks. */
/** How many library titles the last file read held, to tell the user what the phone really sent. */
// shortcut: a global for one number, fine while one sync runs at a time
internal var lastFileFavorites = 0

fun importBackup(
    bytes: ByteArray,
    entries: List<Entry>,
    sourceName: (Long) -> String?,
): Pair<List<Entry>, Int> {
    val gzipped = bytes.size > 1 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()
    val plain = if (gzipped) GZIPInputStream(bytes.inputStream()).readBytes() else bytes
    val backup = ProtoBuf.decodeFromByteArray<SyncBackup>(plain)
    val all = entries.associateByTo(LinkedHashMap()) { it.key }
    var skipped = 0
    val categoryNames = backup.categories.associate { it.order to it.name }
    lastFileFavorites = backup.manga.count { it.favorite }
    backup.manga.forEach { manga ->
        val source = sourceName(manga.source)
        if (source == null) {
            if (manga.favorite) skipped++
            return@forEach
        }
        if (!manga.favorite) {
            // Taken out of the library on another device, after this PC last saw it in there
            val known = all[Entry(source, manga.url, manga.title).key]
            val seenAt = known?.syncedFav
            // A title from a source only the phone has could not have been added here: the phone's word is final
            val dropped = source.startsWith(PHONE_ONLY) || (seenAt != null && manga.favoriteModifiedAt > seenAt)
            if (known != null && known.saved && dropped) all[known.key] = known.copy(saved = false, syncedFav = null)
            return@forEach
        }
        val incoming = Entry(source, manga.url, manga.title, manga.cover)
        val known = all[incoming.key] ?: incoming
        if (known.moved || known.removed) return@forEach
        val readThere = manga.chapters.filter { it.read }.associate { it.url to it.version }
        val unreadThere = manga.chapters.filter { c -> !c.read && known.synced[c.url].let { it != null && c.version > it } }.map { it.url }.toSet()
        // Read more recently on the phone: carry on from where it stopped
        val last = manga.history.maxByOrNull { it.lastRead }?.takeIf { it.lastRead > known.lastReadAt }
        all[incoming.key] = known.copy(
            lastChapter = last?.url ?: known.lastChapter,
            lastReadAt = last?.lastRead ?: known.lastReadAt,
            page = if (last == null) known.page else manga.chapters.firstOrNull { it.url == last.url }?.lastPage?.toInt() ?: 0,
            saved = true,
            cover = known.cover ?: manga.cover,
            // Read anywhere is read
            read = (known.read + readThere.keys) - unreadThere - (known.unread - known.read),
            synced = readThere,
            syncedFav = manga.favoriteModifiedAt,
            genres = manga.genres.toSet(),
            info = PhoneInfo(
                chapters = manga.chapters.size,
                bookmarked = manga.chapters.any { it.bookmark },
                completed = manga.status == 2,
                added = manga.dateAdded,
                updated = manga.modified,
                latest = manga.chapters.maxOfOrNull { it.dateUpload } ?: 0,
                fetched = manga.chapters.maxOfOrNull { it.dateFetch } ?: 0,
            ),
            categories = manga.categories.mapNotNull { categoryNames[it] }.toSet(),
            tracks = manga.tracking.map {
                Track(trackers[it.syncId] ?: "Tracker ${it.syncId}", it.title, it.progress, it.total, it.score, statuses[it.status] ?: "", it.url)
            },
        )
    }
    return all.values.toList() to skipped
}

/** The library and reading places, in one JSON file under the user's app data. */
class Store(private val file: File = File(dataDir(), "library.json")) {

    private val json = Json { ignoreUnknownKeys = true }

    var entries by mutableStateOf(load())
        private set

    private fun load(): List<Entry> {
        if (!file.exists()) return emptyList()
        return runCatching { json.decodeFromString<List<Entry>>(file.readText()).merged() }.getOrElse {
            // Kept aside, not overwritten by the next save
            file.copyTo(File(file.path + ".unreadable"), overwrite = true)
            emptyList()
        }
    }

    private val syncMemory = File(file.parentFile, "sync-file.txt")

    /** The phone's sync file picked last time. */
    var syncFile: File?
        get() = syncMemory.takeIf { it.exists() }?.readText()?.trim()?.let(::File)?.takeIf { it.exists() }
        set(v) {
            syncMemory.parentFile.mkdirs()
            if (v != null) syncMemory.writeText(v.path)
        }

    fun get(entry: Entry) = entries.firstOrNull { it.key == entry.key } ?: entry

    fun put(entry: Entry) = replace(entries.filter { it.key != entry.key } + entry)

    fun replace(all: List<Entry>) {
        @Suppress("NAME_SHADOWING")
        val all = all.merged()
        entries = all
        file.parentFile.mkdirs()
        val next = File(file.path + ".tmp")
        next.writeText(json.encodeToString<List<Entry>>(all))
        Files.move(next.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    companion object {
        fun dataDir() = File(System.getenv("APPDATA") ?: System.getProperty("user.home"), "TachiRedo")
    }
}
