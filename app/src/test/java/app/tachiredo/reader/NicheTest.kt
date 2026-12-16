package app.tachiredo.reader

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs

class NicheTest {
    @Test
    fun `glossary replaces whole words only`() {
        val g = "Sung = Seong\nHunter = Slayer\nbroken line\n = empty"
        assertEquals("Seong is a Slayer. Sunglasses stay.", Glossary.apply("Sung is a hunter. Sunglasses stay.", g))
        assertEquals("costs \$5", Glossary.apply("costs gold", "gold = \$5"))
    }

    @Test
    fun `mood follows brightness and loops cleanly`() {
        assertEquals(Mood.Scene.DARK, Mood.of(30))
        assertEquals(Mood.Scene.BRIGHT, Mood.of(240))
        val s = Mood.samples(Mood.Scene.CALM)
        assertTrue(abs(s.first() - s.last()) < 400)
    }
}
