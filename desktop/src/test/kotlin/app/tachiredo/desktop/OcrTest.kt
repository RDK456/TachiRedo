package app.tachiredo.desktop

import org.jetbrains.skia.EncodedImageFormat
import java.awt.Color
import java.awt.Font
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OcrTest {
    @Test
    fun readsTextFromAPicture() {
        if (!System.getProperty("os.name").startsWith("Windows")) return
        val picture = BufferedImage(900, 260, BufferedImage.TYPE_INT_RGB)
        picture.createGraphics().apply {
            color = Color.WHITE
            fillRect(0, 0, 900, 260)
            color = Color.BLACK
            font = Font("Arial", Font.PLAIN, 72)
            drawString("Hello brave dragon", 40, 160)
            dispose()
        }
        val png = ByteArrayOutputStream().also { ImageIO.write(picture, "png", it) }.toByteArray()
        val text = Ocr.read(listOf(png)).single()
        assertTrue("dragon" in text.lowercase(), "read: '$text'")
    }

    @Test
    fun findsTheLineInThePages() {
        assertEquals(listOf(2), DialogueIndex.match(listOf("nothing", "I will become\nking"), "become king").map { it.first })
    }

    @Test
    fun readsTheTranslatorsAnswer() {
        assertEquals("Hello there", Ocr.translated("""[[["Hello ","a"],["there","b"]],null,"ja"]"""))
    }
}
