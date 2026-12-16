package app.tachiredo.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HealthTest {
    @Test
    fun scoreLooksAtTheLastTries() {
        assertNull(SourceHealth.percent("11"))
        assertEquals(75, SourceHealth.percent("1110"))
        assertEquals(20, SourceHealth.add("1".repeat(30), false).length)
    }

    @Test
    fun gaps() {
        assertEquals(listOf(3, 6), missingNumbers(listOf(1f, 2f, 4f, 4.5f, 5f, 7f)))
        assertEquals(emptyList(), missingNumbers(listOf(1f, 20240101f)))
    }
}
