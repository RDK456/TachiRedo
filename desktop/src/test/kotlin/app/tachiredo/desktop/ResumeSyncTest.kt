@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package app.tachiredo.desktop

import kotlinx.serialization.encodeToByteArray
import kotlinx.serialization.protobuf.ProtoBuf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ResumeSyncTest {
    private fun file(page: Long, readAt: Long) = ProtoBuf.encodeToByteArray(
        SyncBackup(listOf(SyncManga(1, "/m", "T", chapters = listOf(SyncChapter("/c", "1", lastPage = page)), history = listOf(SyncHistory("/c", readAt))))),
    )

    @Test
    fun phonePageComesToThePc() {
        val entry = importBackup(file(7, 500), emptyList(), { "ONE" }).first.single()
        assertEquals("/c" to 7, entry.lastChapter to entry.page)
    }

    @Test
    fun pcPageGoesToThePhoneUnlessThePhoneReadLater() {
        val pc = Entry("ONE", "/m", "T", saved = true, lastChapter = "/c", lastReadAt = 900, page = 12)
        val out = writeBack(file(7, 500), listOf(pc), { 1L }, 1).first
        assertEquals(12, importBackup(out, emptyList(), { "ONE" }).first.single().page)
        val newer = writeBack(file(7, 2_000), listOf(pc), { 1L }, 1).first
        assertEquals(7, importBackup(newer, emptyList(), { "ONE" }).first.single().page)
    }

    @Test
    fun phoneToPcToSecondPhoneAndBack() {
        // Phone A stops on page 7, the PC picks it up and reads on to 20
        val onPc = importBackup(file(7, 500), emptyList(), { "ONE" }).first.single()
        val shared = writeBack(file(7, 500), listOf(onPc.copy(saved = true, page = 20, lastReadAt = 900)), { 1L }, 1).first
        // Phone B pulls the shared file, then stops on 33 later; the PC, still open on 20, is offered 33
        val onB = importBackup(shared, emptyList(), { "ONE" }).first.single()
        assertEquals(20, onB.page)
        val pulled = importBackup(file(33, 2_000), emptyList(), { "ONE" }).first.single()
        assertEquals(33, otherDevicePage(pulled, "/c", setOf(20), 40))
    }

    @Test
    fun discoverSavesRoundTrip() {
        assertNull(discoverIn(file(0, 0)))
        val out = withDiscover(withDiscover(file(0, 0), "{}"), "{\"saved\":[5]}")
        assertEquals("{\"saved\":[5]}", discoverIn(out))
    }

    @Test
    fun aTitleThePhoneMovedAwayIsNotHandedBack() {
        val old = Entry("phone:1", "/old", "Moved", saved = true)
        // Not in the phone's file at all: the PC must not add it
        val out = writeBack(file(7, 500), listOf(old), { 1L }, 1).first
        assertEquals(1, importBackup(out, emptyList(), { "ONE" }).first.size)
    }
}
