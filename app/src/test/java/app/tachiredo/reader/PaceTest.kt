package app.tachiredo.reader

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PaceTest {
    private fun after(gap: Long): Int {
        val pace = Pace()
        var now = 1_000_000L
        var ahead = pace.ahead(now)
        repeat(12) {
            now += gap
            ahead = pace.ahead(now)
        }
        return ahead
    }

    @Test
    fun `faster readers get the next chapter earlier`() {
        assertEquals(15, after(1_000))
        assertEquals(10, after(3_000))
        assertEquals(5, after(20_000))
    }

    @Test
    fun `long breaks are ignored`() {
        assertEquals(5, after(600_000))
    }
}
