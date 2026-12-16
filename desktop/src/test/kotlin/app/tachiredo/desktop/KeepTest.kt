package app.tachiredo.desktop

import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.io.path.createTempDirectory
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KeepTest {
    @Test
    fun keepsFourteenDaysAndNeverOverwritesADay() {
        val root = createTempDirectory().toFile()
        try {
            TimeMachine.save(root, "2026-01-01")
            assertEquals(0, TimeMachine.days(root).size)
            File(root, "library.json").writeText("first")
            TimeMachine.save(root, "2026-01-01")
            File(root, "library.json").writeText("second")
            TimeMachine.save(root, "2026-01-01")
            assertEquals("first", TimeMachine.days(root).single().readText())
            (2..20).forEach { TimeMachine.save(root, "2026-01-%02d".format(it)) }
            assertEquals(14, TimeMachine.days(root).size)
            assertEquals("2026-01-20.json", TimeMachine.days(root).first().name)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun shrinksOnlyFinishedChaptersAndLeavesJunkAlone() {
        val root = createTempDirectory().toFile()
        try {
            val image = BufferedImage(400, 600, BufferedImage.TYPE_INT_RGB)
            for (x in 0 until 400) for (y in 0 until 600) image.setRGB(x, y, (x / 2 shl 16) or (y / 3 shl 8) or Random(x * 601 + y).nextInt(24))
            val done = File(root, "done-chapter").apply { mkdirs() }
            val half = File(root, "half-chapter").apply { mkdirs() }
            ImageIO.write(image, "png", File(done, "0000"))
            ImageIO.write(image, "png", File(half, "0000"))
            File(done, "0001").writeText("not a picture")
            File(done, "done").writeText("")
            val before = File(half, "0000").length()
            val (pages, saved) = Shrink.folder(root)
            assertEquals(1, pages)
            assertTrue(saved > 0)
            assertTrue(Shrink.isWebp(File(done, "0000").readBytes()))
            assertEquals(before, File(half, "0000").length())
            assertEquals("not a picture", File(done, "0001").readText())
            assertEquals(0, Shrink.folder(root).first)
        } finally {
            root.deleteRecursively()
        }
    }
}
