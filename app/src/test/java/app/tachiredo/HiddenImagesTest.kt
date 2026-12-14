package app.tachiredo

import app.tachiredo.erase.HiddenImage
import app.tachiredo.erase.HiddenImages
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class HiddenImagesTest {

    @Test
    fun `images survive a restart, helpers go with their image, ids are never reused`(@TempDir dir: File) {
        val file = File(dir, "hidden")
        val store = HiddenImages(file)
        val first = store.add(HiddenImage(aspect = 2f, thumbnail = byteArrayOf(1, 2)))
        store.add(HiddenImage(parentId = first, pageId = 7))
        store.delete(first)
        val second = store.add(HiddenImage(aspect = 3f))

        val reloaded = HiddenImages(file)
        reloaded.images.value.map { it.id } shouldBe listOf(second)
        reloaded.rules.single().aspect shouldBe 3f
        second shouldBe 3L
    }
}
