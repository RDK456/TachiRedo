package app.tachiredo.reader

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class BubblesTest {
    // Dark art with one light bubble at 20..59 x 30..59, with a dark letter in its middle
    private fun light(x: Int, y: Int) = x in 20..59 && y in 30..59 && !(x in 38..42 && y in 43..47)

    @Test
    fun `finds the bubble from inside it and from its lettering`() {
        val box = Bubbles.Box(20, 30, 60, 60)
        assertEquals(box, Bubbles.find(200, 200, 25, 35, ::light))
        assertEquals(box, Bubbles.find(200, 200, 40, 45, ::light))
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
