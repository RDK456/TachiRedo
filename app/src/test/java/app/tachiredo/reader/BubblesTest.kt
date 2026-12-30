package app.tachiredo.reader

import app.tachiredo.shared.Bubbles
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BubblesTest {
    private fun letter(x: Int, y: Int) = x in 38..42 && y in 43..47

    // Dark art with one light bubble at 20..59 x 30..59, with a dark letter in its middle
    private fun light(x: Int, y: Int) = x in 20..59 && y in 30..59 && !letter(x, y)

    private val box = Bubbles.Box(17, 27, 63, 63)

    @Test
    fun `finds the bubble from inside it and from its lettering`() {
        assertEquals(box, Bubbles.find(200, 200, 25, 35, ::light)?.box)
        assertEquals(box, Bubbles.find(200, 200, 40, 45, ::light)?.box)
    }

    @Test
    fun `the mask holds the lettering and leaves the corners of the art out`() {
        val shape = Bubbles.find(200, 200, 25, 35, ::light)!!
        fun at(x: Int, y: Int) = shape.mask[(y - box.top) * box.width + (x - box.left)]
        assertTrue(at(40, 45))
        assertFalse(at(box.left, box.top) && at(box.right - 1, box.top) && at(box.left, box.bottom - 1))
    }

    @Test
    fun `a dark bubble with light lettering is found too`() {
        assertEquals(box, Bubbles.find(200, 200, 25, 35) { x, y -> !light(x, y) }?.box)
    }

    @Test
    fun `all bubbles come in reading order`() {
        fun two(x: Int, y: Int) = light(x, y) || light(x - 100, y)
        assertEquals(listOf(17, 117), Bubbles.all(200, 200, rtl = false, ::two).map { it.box.left })
        assertEquals(listOf(117, 17), Bubbles.all(200, 200, rtl = true, ::two).map { it.box.left })
    }

    @Test
    fun `art, open paper, specks and taps off the page give nothing`() {
        assertNull(Bubbles.find(200, 200, 150, 150, ::light))
        assertNull(Bubbles.find(200, 200, 5, 5) { _, _ -> true })
        assertNull(Bubbles.find(200, 200, 5, 5) { x, y -> x in 4..6 && y in 4..6 })
        assertNull(Bubbles.find(200, 200, -1, 500, ::light))
        // A white gutter between panels runs the whole width: it is not a bubble
        assertNull(Bubbles.find(200, 200, 100, 100) { _, y -> y in 90..110 })
    }
}
