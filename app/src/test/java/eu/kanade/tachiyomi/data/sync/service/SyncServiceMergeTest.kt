package eu.kanade.tachiyomi.data.sync.service

import eu.kanade.domain.sync.SyncPreferences
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.backup.models.BackupCategory
import eu.kanade.tachiyomi.data.backup.models.BackupChapter
import eu.kanade.tachiyomi.data.backup.models.BackupHistory
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test

class SyncServiceMergeTest {

    private val syncPreferences = mockk<SyncPreferences> {
        every { uniqueDeviceID() } returns "device"
    }

    private val service = object : SyncService(mockk(), Json, syncPreferences) {
        override suspend fun doSync(syncData: SyncData): Backup? = null

        fun merge(local: Backup, remote: Backup) = mergeSyncData(SyncData(backup = local), SyncData(backup = remote))
    }

    private val categories = listOf(BackupCategory(name = "Reading", order = 1))

    private fun manga(
        favorite: Boolean,
        version: Long,
        favoriteModifiedAt: Long?,
        categories: List<Long> = emptyList(),
        dateAdded: Long = 0,
    ) = BackupManga(source = 1, url = "/manga/1", title = "Manga").apply {
        this.favorite = favorite
        this.version = version
        this.favoriteModifiedAt = favoriteModifiedAt
        this.categories = categories
        this.dateAdded = dateAdded
    }

    private fun mergedManga(local: BackupManga, remote: BackupManga): BackupManga {
        val merged = service.merge(
            local = Backup(backupManga = listOf(local), backupCategories = categories),
            remote = Backup(backupManga = listOf(remote), backupCategories = categories),
        )
        return merged.backup!!.backupManga.single()
    }

    @Test
    fun `a removal survives a later library update on the other device`() {
        // The other device refreshed the entry after this one removed it, so its version is higher
        val local = manga(favorite = false, version = 3, favoriteModifiedAt = 200)
        val remote = manga(favorite = true, version = 5, favoriteModifiedAt = 100, categories = listOf(1))

        val merged = mergedManga(local, remote)

        merged.favorite shouldBe false
        merged.favoriteModifiedAt shouldBe 200
        merged.version shouldBe 5
    }

    @Test
    fun `a re-add on the other device wins over an older removal with a higher version`() {
        val local = manga(favorite = false, version = 5, favoriteModifiedAt = 100)
        val remote = manga(favorite = true, version = 3, favoriteModifiedAt = 200, categories = listOf(1), dateAdded = 42)

        val merged = mergedManga(local, remote)

        merged.favorite shouldBe true
        merged.favoriteModifiedAt shouldBe 200
        merged.dateAdded shouldBe 42
        merged.categories shouldContainExactly listOf(1L)
    }

    @Test
    fun `the newer version keeps its library state when it also changed it last`() {
        val local = manga(favorite = true, version = 5, favoriteModifiedAt = 200, categories = listOf(1))
        val remote = manga(favorite = false, version = 3, favoriteModifiedAt = 100)

        val merged = mergedManga(local, remote)

        merged.favorite shouldBe true
        merged.categories shouldContainExactly listOf(1L)
    }

    private fun reading(page: Long, version: Long, readAt: Long?, read: Boolean = false) =
        manga(favorite = true, version = 1, favoriteModifiedAt = 1).apply {
            chapters = listOf(BackupChapter(url = "/c/1", name = "1", read = read, lastPageRead = page, version = version))
            history = listOfNotNull(readAt?.let { BackupHistory("/c/1", it, readDuration = it) })
        }

    @Test
    fun `the page from the phone that read last wins over a higher version`() {
        val merged = mergedManga(reading(page = 14, version = 9, readAt = 100), reading(page = 31, version = 2, readAt = 200))

        merged.chapters.single().lastPageRead shouldBe 31
        merged.chapters.single().version shouldBe 10
    }

    @Test
    fun `going back to an earlier page on the last phone is kept`() {
        val merged = mergedManga(reading(page = 3, version = 2, readAt = 300), reading(page = 31, version = 9, readAt = 200))

        merged.chapters.single().lastPageRead shouldBe 3
    }

    @Test
    fun `without read times the version decides as before`() {
        val merged = mergedManga(reading(page = 14, version = 9, readAt = null), reading(page = 31, version = 2, readAt = 200))

        merged.chapters.single().lastPageRead shouldBe 14
    }

    @Test
    fun `marking a chapter unread is not undone by an older read`() {
        val merged = mergedManga(reading(page = 0, version = 9, readAt = 100), reading(page = 31, version = 2, readAt = 200, read = true))

        merged.chapters.single().read shouldBe false
    }

    @Test
    fun `history from both phones is kept once per chapter`() {
        val merged = mergedManga(reading(page = 14, version = 9, readAt = 100), reading(page = 31, version = 2, readAt = 200))

        merged.history.single().lastRead shouldBe 200
    }

    @Test
    fun `syncing again with the result changes nothing`() {
        val once = mergedManga(reading(page = 14, version = 9, readAt = 100), reading(page = 31, version = 2, readAt = 200))
        val again = mergedManga(reading(page = 14, version = 9, readAt = 100), once)

        again.chapters.single().lastPageRead shouldBe 31
        again.chapters.single().version shouldBe 10
    }

    @Test
    fun `it does not matter which phone syncs first`() {
        val one = mergedManga(reading(page = 31, version = 2, readAt = 200), reading(page = 14, version = 9, readAt = 100))

        one.chapters.single().lastPageRead shouldBe 31
    }

    @Test
    fun `equal read times fall back to the version`() {
        val merged = mergedManga(reading(page = 14, version = 9, readAt = 200), reading(page = 31, version = 2, readAt = 200))

        merged.chapters.single().lastPageRead shouldBe 14
    }

    @Test
    fun `a missing library change time counts as the oldest`() {
        val local = manga(favorite = true, version = 5, favoriteModifiedAt = null)
        val remote = manga(favorite = false, version = 3, favoriteModifiedAt = 100)

        mergedManga(local, remote).favorite shouldBe false
    }
}
