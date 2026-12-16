package app.tachiredo.reader

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PageHashTest {
    private val falling = IntArray(72) { 255 - (it % 9) * 28 }
    private val rising = IntArray(72) { (it % 9) * 28 }

    @Test
    fun `the same picture with noise matches and a different one does not`() {
        val hash = PageHash.of(falling)!!
        val noisy = IntArray(72) { falling[it] + it % 3 }
        assertTrue(PageHash.matches(PageHash.of(noisy)!!, listOf(hash)))
        assertFalse(PageHash.matches(PageHash.of(rising)!!, listOf(hash)))
        assertEquals(64, PageHash.distance(hash, PageHash.of(rising)!!))
    }

    @Test
    fun `a blank page has no fingerprint`() {
        assertNull(PageHash.of(IntArray(72) { 250 }))
    }
}
