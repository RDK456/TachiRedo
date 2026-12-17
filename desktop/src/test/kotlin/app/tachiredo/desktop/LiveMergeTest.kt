package app.tachiredo.desktop

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.encodeToByteArray
import kotlinx.serialization.protobuf.ProtoBuf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalSerializationApi::class)
class LiveMergeTest {
    private fun file(read: Boolean, version: Long, favorite: Boolean = true, favoriteAt: Long = 10) = ProtoBuf.encodeToByteArray(
        SyncBackup(manga = listOf(SyncManga(7, "/t", "T", favorite = favorite, favoriteModifiedAt = favoriteAt, chapters = listOf(SyncChapter("/t/1", read = read, version = version))))),
    )

    private fun take(bytes: ByteArray, entries: List<Entry>) = importBackup(bytes, entries) { "S" }.first

    @Test
    fun `unread on the phone arrives, an older file takes nothing away`() {
        val read = take(file(read = true, version = 5), emptyList())
        assertFalse("/t/1" in take(file(read = false, version = 6), read).single().read)
        assertTrue("/t/1" in take(file(read = false, version = 5), read).single().read)
        assertTrue("/t/1" in take(file(read = false, version = 2), read).single().read)
    }

    @Test
    fun `read here and not yet sent is not taken for unread there`() {
        val here = take(file(read = false, version = 5), emptyList()).map { it.copy(read = setOf("/t/1")) }
        assertTrue("/t/1" in take(file(read = false, version = 9), here).single().read)
    }

    @Test
    fun `removed on the phone arrives, an older file removes nothing`() {
        val saved = take(file(read = true, version = 5), emptyList())
        assertFalse(take(file(read = true, version = 5, favorite = false, favoriteAt = 20), saved).single().saved)
        assertTrue(take(file(read = true, version = 5, favorite = false, favoriteAt = 3), saved).single().saved)
        assertEquals(emptyList(), take(file(read = true, version = 5, favorite = false, favoriteAt = 20), emptyList()))
    }
}
