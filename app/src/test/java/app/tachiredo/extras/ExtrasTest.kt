package app.tachiredo.extras

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ExtrasTest {
    @Test
    fun `reads characters and tolerates a title AniList does not know`() {
        val json = """{"data":{"Media":{"characters":{"edges":[{"role":"MAIN","node":{"name":{"full":"Fern"},"image":{"medium":null}}}]}}}}"""
        assertEquals(listOf(Lookups.Character("Fern", "Main", null)), Lookups.parseCharacters(json))
        assertEquals(emptyList<Lookups.Character>(), Lookups.parseCharacters("""{"data":{"Media":null}}"""))
    }

    @Test
    fun `reads where an anime ended`() {
        assertTrue(Lookups.parseAnime("""{"title":"X","anime":{"start":"Chap 1","end":"Chap 60"}}""")!!.contains("Anime ends: Chap 60"))
        assertNull(Lookups.parseAnime("""{"title":"X","anime":{"start":null,"end":null}}"""))
        assertNull(Lookups.parseAnime("{}"))
    }

    @Test
    fun `minutes for a chapter come from how this series was read`() {
        assertEquals(4, chapterMinutes(listOf(240_000L, 250_000L, 230_000L, 0L)))
        assertEquals(6, chapterMinutes(emptyList()))
        assertEquals(6, chapterMinutes(listOf(3_000L)))
    }

    @Test
    fun `the year in manga counts only that year`() {
        val rows = listOf(Read("A", 2026, 600_000), Read("A", 2026, 600_000), Read("B", 2026, 60_000), Read("C", 2025, 999))
        assertEquals(Wrapped(chapters = 3, minutes = 21, top = listOf("A" to 2, "B" to 1)), wrapped(rows, 2026))
    }

    @Test
    fun `a pin opens the vault only when it matches`() {
        val stored = hashPin("4821")
        assertTrue(pinMatches("4821", stored))
        assertTrue(!pinMatches("4822", stored))
        assertTrue(!pinMatches("4821", ""))
    }
}
