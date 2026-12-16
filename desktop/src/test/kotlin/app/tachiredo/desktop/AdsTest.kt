package app.tachiredo.desktop

import java.awt.Color
import java.awt.image.BufferedImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AdsTest {
    private fun page(width: Int, height: Int, flip: Boolean): BufferedImage {
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val g = image.createGraphics()
        for (i in 0 until 9) {
            val v = if (flip) i * 28 else 255 - i * 28
            g.color = Color(v, v, v)
            g.fillRect(i * width / 9, 0, width / 9 + 1, height)
        }
        g.dispose()
        return image
    }

    @Test
    fun sameLookAtAnotherSizeMatches() {
        val big = AdPages.hash(page(900, 1200, false))!!
        assertTrue(PageHash.matches(AdPages.hash(page(450, 600, false))!!, listOf(big)))
        assertTrue(!PageHash.matches(AdPages.hash(page(900, 1200, true))!!, listOf(big)))
        assertNull(AdPages.hash(BufferedImage(90, 120, BufferedImage.TYPE_INT_RGB)))
    }

    @Test
    fun offsetFollowsThePictures() {
        val mine = 0b1011_0110_1100_0011L
        assertEquals(1, bestOffset(mine, mapOf(0 to mine.inv(), 1 to (mine xor 1L), -1 to mine.inv())))
        assertEquals(0, bestOffset(mine, mapOf(0 to mine.inv(), 2 to mine.inv())))
        assertEquals(0, bestOffset(mine, emptyMap()))
    }

    @Test
    fun aMovedSiteIsRecognised() {
        assertEquals("new-home.net", movedTo("old-home.com", "https://www.new-home.net/"))
        assertNull(movedTo("old-home.com", "https://www.old-home.com/en/"))
        assertNull(movedTo("old-home.com", "https://old-home.com/"))
        assertNull(movedTo("old-home.com", "not a url"))
    }
}
