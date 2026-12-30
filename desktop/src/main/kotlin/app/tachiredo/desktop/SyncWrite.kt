package app.tachiredo.desktop

import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

// Writes what was done here back into the phone's sync file. The file is edited as raw protobuf fields, so every
// part this app does not know about (trackers, categories, settings) stays exactly as the phone wrote it.

private const val CHAPTER_STEP = 100L

/** One protobuf field: [wire] 0 is a number in [num], 2 is bytes in [data], 1 and 5 are kept as raw bytes. */
private class Field(val no: Int, val wire: Int, val num: Long = 0, val data: ByteArray = ByteArray(0))

private fun parse(b: ByteArray): MutableList<Field> {
    val out = mutableListOf<Field>()
    var i = 0
    fun varint(): Long {
        var r = 0L
        var s = 0
        while (true) {
            val x = b[i++].toInt()
            r = r or ((x and 0x7f).toLong() shl s)
            if (x and 0x80 == 0) return r
            s += 7
        }
    }
    while (i < b.size) {
        val tag = varint().toInt()
        val no = tag ushr 3
        when (val wire = tag and 7) {
            0 -> out += Field(no, 0, num = varint())
            2 -> {
                val n = varint().toInt()
                out += Field(no, 2, data = b.copyOfRange(i, i + n))
                i += n
            }
            1, 5 -> {
                val n = if (wire == 1) 8 else 4
                out += Field(no, wire, data = b.copyOfRange(i, i + n))
                i += n
            }
            else -> throw IllegalArgumentException("Not a sync file (wire type $wire)")
        }
    }
    return out
}

private fun encode(fields: List<Field>): ByteArray {
    val o = ByteArrayOutputStream()
    fun varint(v: Long) {
        var x = v
        while (x and 0x7fL.inv() != 0L) {
            o.write(((x and 0x7f) or 0x80).toInt())
            x = x ushr 7
        }
        o.write(x.toInt())
    }
    fields.forEach {
        varint(((it.no shl 3) or it.wire).toLong())
        when (it.wire) {
            0 -> varint(it.num)
            2 -> {
                varint(it.data.size.toLong())
                o.write(it.data)
            }
            else -> o.write(it.data)
        }
    }
    return o.toByteArray()
}

private fun MutableList<Field>.num(no: Int) = firstOrNull { it.no == no && it.wire == 0 }?.num
private fun MutableList<Field>.text(no: Int) = firstOrNull { it.no == no && it.wire == 2 }?.data?.toString(Charsets.UTF_8)
private fun MutableList<Field>.set(no: Int, v: Long) {
    val at = indexOfFirst { it.no == no && it.wire == 0 }
    if (at >= 0) this[at] = Field(no, 0, num = v) else add(Field(no, 0, num = v))
}
private fun MutableList<Field>.text(no: Int, v: String) = add(Field(no, 2, data = v.toByteArray()))

/**
 * [bytes] (a sync or backup file, gzipped or not) with this app's changes added: chapters read here are marked read,
 * chapters marked unread here are marked unread, bookmarks are added, saved titles missing from the file are added, and a
 * title saved here but dropped on the phone is saved again. Titles are never removed. Chapters and titles get a higher version, which is what the phone's merge
 * goes by. [idOf] gives the phone's number for a source name. Returns the new bytes and how many titles changed.
 */
fun writeBack(bytes: ByteArray, entries: List<Entry>, idOf: (String) -> Long?, nowSeconds: Long): Pair<ByteArray, Int> {
    val gzipped = bytes.size > 1 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()
    val plain = if (gzipped) GZIPInputStream(bytes.inputStream()).readBytes() else bytes
    val top = parse(plain)
    val byKey = entries.mapNotNull { e -> idOf(e.source)?.let { (it to e.url) to e } }.toMap()
    // Titles of phone-only sources only ever came from the phone: one it no longer keeps is not handed back to it
    fun fromPhone(e: Entry) = e.source.startsWith(PHONE_ONLY)
    val seen = mutableSetOf<Pair<Long, String>>()
    var changed = 0

    for (at in top.indices) {
        if (top[at].no != 1 || top[at].wire != 2) continue
        val manga = parse(top[at].data)
        val key = (manga.num(1) ?: continue) to (manga.text(2) ?: continue)
        seen += key
        val entry = byKey[key] ?: continue
        var touched = false
        if ((entry.moved || entry.removed) && (manga.num(100) ?: 1L) == 1L) {
            manga.set(100, 0)
            manga.set(107, nowSeconds)
            touched = true
        }
        val phoneReadAt = manga.filter { it.no == 104 && it.wire == 2 }.maxOfOrNull { parse(it.data).num(2) ?: 0 } ?: 0
        for (c in manga.indices) {
            if (manga[c].no != 16 || manga[c].wire != 2) continue
            val chapter = parse(manga[c].data)
            val url = chapter.text(1)
            // The page reading stopped on here, unless the phone has read this title since
            if (url == entry.lastChapter && entry.page > 0 && entry.lastReadAt > phoneReadAt && (chapter.num(6) ?: 0) != entry.page.toLong()) {
                chapter.set(6, entry.page.toLong())
                chapter.set(11, nowSeconds)
                chapter.set(12, (chapter.num(12) ?: 0) + CHAPTER_STEP)
                manga[c] = Field(16, 2, data = encode(chapter))
                touched = true
            }
            val wanted = when {
                (chapter.num(4) ?: 0) == 0L && url in entry.read -> 4 to 1L
                (chapter.num(4) ?: 0) == 1L && url in entry.unread && url !in entry.read -> 4 to 0L
                (chapter.num(5) ?: 0) == 0L && url in entry.bookmarks -> 5 to 1L
                (chapter.num(5) ?: 0) == 1L && url in entry.unmarked && url !in entry.bookmarks -> 5 to 0L
                else -> null
            }
            if (wanted != null) {
                chapter.set(wanted.first, wanted.second)
                // A chapter read and bookmarked here is brought in line in one go
                if (wanted.first == 4 && url in entry.bookmarks && (chapter.num(5) ?: 0) == 0L) chapter.set(5, 1)
                chapter.set(11, nowSeconds)
                // The phone keeps the higher version of a chapter changed on both sides: a bigger step makes this change win
                chapter.set(12, (chapter.num(12) ?: 0) + CHAPTER_STEP)
                manga[c] = Field(16, 2, data = encode(chapter))
                touched = true
            }
        }
        // What was read last goes into the phone's history, so that "continue reading" there starts from here
        val lastUrl = entry.lastChapter
        if (lastUrl != null && entry.lastReadAt > 0) {
            val at = manga.indices.firstOrNull { manga[it].no == 104 && manga[it].wire == 2 && parse(manga[it].data).text(1) == lastUrl }
            if (at == null) {
                val item = mutableListOf<Field>()
                item.text(1, lastUrl)
                item.set(2, entry.lastReadAt)
                manga += Field(104, 2, data = encode(item))
                touched = true
            } else {
                val item = parse(manga[at].data)
                if ((item.num(2) ?: 0) < entry.lastReadAt) {
                    item.set(2, entry.lastReadAt)
                    manga[at] = Field(104, 2, data = encode(item))
                    touched = true
                }
            }
        }
        if (entry.saved && !entry.moved && !fromPhone(entry) && manga.num(100) == 0L) {
            manga.set(100, 1)
            manga.set(107, nowSeconds)
            touched = true
        }
        if (touched) {
            manga.set(109, (manga.num(109) ?: 0) + 1)
            manga.set(106, nowSeconds)
            top[at] = Field(1, 2, data = encode(manga))
            changed++
        }
    }
    // Saved here, never seen by the phone. Its chapters come with the phone's next library update.
    byKey.filter { (k, e) -> e.saved && !fromPhone(e) && k !in seen }.forEach { (k, e) ->
        val manga = mutableListOf<Field>()
        manga.set(1, k.first)
        manga.text(2, e.url)
        manga.text(3, e.title)
        e.cover?.let { manga.text(9, it) }
        manga.set(13, nowSeconds * 1000)
        manga.set(100, 1)
        manga.set(107, nowSeconds)
        manga.set(109, 1)
        top += Field(1, 2, data = encode(manga))
        changed++
    }
    val out = encode(top)
    if (!gzipped) return out to changed
    val z = ByteArrayOutputStream()
    GZIPOutputStream(z).use { it.write(out) }
    return z.toByteArray() to changed
}

private const val DISCOVER_KEY = "tachiredo_discover"

private fun unzipped(bytes: ByteArray) =
    if (bytes.size > 1 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()) GZIPInputStream(bytes.inputStream()).readBytes() else bytes

/** The phone's Discover saves and feeds as it keeps them (one setting holding JSON), or null if the file has none. */
fun discoverIn(bytes: ByteArray): String? = parse(unzipped(bytes)).filter { it.no == 104 && it.wire == 2 }
    .map { parse(it.data) }.firstOrNull { it.text(1) == DISCOVER_KEY }
    ?.let { pref -> pref.firstOrNull { it.no == 2 && it.wire == 2 }?.let { v -> parse(v.data).firstOrNull { it.no == 2 && it.wire == 2 }?.let { parse(it.data).text(1) } } }

/** [bytes] with the Discover saves set to [json], everything else as it was. */
fun withDiscover(bytes: ByteArray, json: String): ByteArray {
    val top = parse(unzipped(bytes))
    top.removeAll { it.no == 104 && it.wire == 2 && parse(it.data).text(1) == DISCOVER_KEY }
    val inner = mutableListOf<Field>().apply { text(1, json) }
    val value = mutableListOf<Field>().apply {
        text(1, "eu.kanade.tachiyomi.data.backup.models.StringPreferenceValue")
        add(Field(2, 2, data = encode(inner)))
    }
    val pref = mutableListOf<Field>().apply {
        text(1, DISCOVER_KEY)
        add(Field(2, 2, data = encode(value)))
    }
    top += Field(104, 2, data = encode(pref))
    val out = encode(top)
    if (unzipped(bytes) === bytes) return out
    val z = ByteArrayOutputStream()
    GZIPOutputStream(z).use { it.write(out) }
    return z.toByteArray()
}
