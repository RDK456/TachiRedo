package app.tachiredo.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExtrasTest {
    @Test
    fun parsesLookups() {
        val json = """{"data":{"Media":{"characters":{"edges":[{"role":"MAIN","node":{"name":{"full":"Fern"},"image":{"medium":null}}}]}}}}"""
        assertEquals(listOf(Lookups.Character("Fern", "Main", null)), Lookups.parseCharacters(json))
        assertEquals(emptyList(), Lookups.parseCharacters("""{"data":{"Media":null}}"""))
        assertTrue(Lookups.parseAnime("""{"title":"X","anime":{"end":"Chap 60"}}""")!!.contains("Chap 60"))
        assertNull(Lookups.parseAnime("""{"anime":null}"""))
    }

    @Test
    fun vaultHidesUntilUnlocked() {
        val a = Entry("S", "/a", "A")
        val b = Entry("S", "/b", "B")
        assertEquals(listOf(b), Vault.visible(listOf(a, b), setOf(a.key), open = false))
        assertEquals(listOf(a, b), Vault.visible(listOf(a, b), setOf(a.key), open = true))
        val pin = hashPin("4821")
        assertTrue(pinMatches("4821", pin))
        assertFalse(pinMatches("0000", pin))
    }
}
