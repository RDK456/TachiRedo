package app.tachiredo.desktop

import java.awt.Color
import java.awt.image.BufferedImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReaderExtrasTest {
    @Test
    fun cutsTheBubbleOutOfAPage() {
        val page = BufferedImage(800, 1200, BufferedImage.TYPE_INT_RGB)
        page.createGraphics().apply {
            color = Color.DARK_GRAY
            fillRect(0, 0, 800, 1200)
            color = Color.WHITE
            fillOval(200, 300, 300, 200)
            // Lettering: a bubble with nothing in it is not one
            color = Color.BLACK
            fillRect(300, 380, 100, 30)
            dispose()
        }
        val bubble = bubbleAt(page, 350f, 400f)!!
        assertTrue(bubble.width in 290..330, "width ${bubble.width}")
        assertTrue(bubble.height in 190..230, "height ${bubble.height}")
        assertNull(bubbleAt(page, 700f, 1100f))
    }

    @Test
    fun autoScrollSpeeds() {
        assertEquals(80, AutoScroll.next(0, 'a', 0))
        assertEquals(140, AutoScroll.next(0, 'a', 140))
        assertEquals(0, AutoScroll.next(140, 'a', 140))
        assertEquals(20, AutoScroll.next(30, '-', 0))
        assertEquals(0, AutoScroll.next(0, '+', 0))
    }
}
