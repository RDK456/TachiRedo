package app.tachiredo.desktop

import kotlin.test.Test
import kotlin.test.assertEquals

class SpreadTest {
    @Test
    fun coverAloneThenFacingPairs() {
        assertEquals(listOf(0..0, 1..2, 1..2, 3..4, 3..4, 5..5), (0..5).map { spread(it, 6) })
        assertEquals(0..0, spread(-1, 6))
    }
}
