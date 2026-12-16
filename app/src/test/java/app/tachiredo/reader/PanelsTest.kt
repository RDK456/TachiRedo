package app.tachiredo.reader

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PanelsTest {
    private val drawn = listOf(Panel(10, 10, 55, 90), Panel(65, 10, 110, 90), Panel(10, 110, 110, 190))
    private fun blank(x: Int, y: Int) = drawn.none { x >= it.left && x < it.right && y >= it.top && y < it.bottom }

    @Test
    fun rowsThenColumns() {
        assertEquals(drawn, Panels.find(120, 200, false, ::blank))
    }

    @Test
    fun rightToLeftFlipsTheRow() {
        assertEquals(listOf(drawn[1], drawn[0], drawn[2]), Panels.find(120, 200, true, ::blank))
    }

    @Test
    fun emptyPageIsOnePanel() {
        assertEquals(listOf(Panel(0, 0, 50, 50)), Panels.find(50, 50, false) { _, _ -> true })
    }
}
