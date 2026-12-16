package app.tachiredo.source

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MissingExtensionsTest {
    @Test
    fun `only extensions that the library needs and that are not installed`() {
        val available = mapOf("one" to listOf(1L, 2L), "two" to listOf(3L), "three" to listOf(4L))
        val installed = mapOf("two" to listOf(3L))
        assertEquals(setOf("one"), missingExtensionPackages(setOf(2L, 3L, 9L), available, installed))
    }
}
