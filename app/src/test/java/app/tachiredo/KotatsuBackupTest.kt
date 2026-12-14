package app.tachiredo

import app.tachiredo.backup.KotatsuBackup
import app.tachiredo.backup.KotatsuProgress
import app.tachiredo.source.kotatsuId
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import org.junit.jupiter.api.Test
import tachiyomi.domain.chapter.model.Chapter
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class KotatsuBackupTest {

    private val manga = """{"id":7,"title":"T","url":"/m/7","cover_url":"c","source":"MANGADEX","state":"FINISHED"}"""

    private fun backup() = ByteArrayOutputStream().also { bytes ->
        ZipOutputStream(bytes).use { zip ->
            fun entry(name: String, text: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
            entry("categories", """[{"category_id":3,"sort_key":1,"title":"Later"}]""")
            entry("favourites", """[{"manga_id":7,"category_id":3,"created_at":5,"manga":$manga}]""")
            entry("history", """[{"manga_id":7,"chapter_id":22,"page":4,"updated_at":9,"manga":$manga}]""")
        }
    }.toByteArray()

    @Test
    fun `favourites, categories and history are converted`() {
        val result = KotatsuBackup.read(backup().inputStream())

        val entry = result.backup.backupManga.single()
        entry.source shouldBe kotatsuId("MANGADEX")
        entry.favorite shouldBe true
        entry.categories shouldBe listOf(0L)
        result.backup.backupCategories.single().name shouldBe "Later"
        result.pending[entry.source to "/m/7"]!!.page shouldBe 4
    }

    @Test
    fun `older chapters become read and the current one keeps its page`() {
        val progress = KotatsuBackup.read(backup().inputStream()).pending.values.single()
        val chapters = listOf(23L, 22L, 21L).mapIndexed { index, id ->
            Chapter.create().copy(
                id = id,
                sourceOrder = index.toLong(),
                memo = buildJsonObject { put("id", JsonPrimitive(id)) },
            )
        }

        val (updates, target) = KotatsuProgress.plan(chapters, progress)!!

        target!!.id shouldBe 22L
        updates.map { Triple(it.id, it.read, it.lastPageRead) } shouldBe
            listOf(Triple(22L, null, 4L), Triple(21L, true, null))
        KotatsuProgress.plan(chapters.take(1), progress) shouldBe null
    }
}
