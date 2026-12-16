package app.tachiredo.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AutoSwitchTest {
    @Test
    fun picksTheFullestAndOnlyWhenAllowed() {
        val found = listOf("a" to 40, "b" to 120, "c" to 90)
        assertEquals("b", autoSwitchTarget(found, read = 50, on = true))
        assertNull(autoSwitchTarget(found, read = 50, on = false))
        assertNull(autoSwitchTarget(found, read = 200, on = true))
        assertNull(autoSwitchTarget(listOf("a" to 0), read = 0, on = true))
    }
}
