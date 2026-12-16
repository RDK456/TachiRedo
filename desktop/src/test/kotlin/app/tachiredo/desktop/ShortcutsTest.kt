package app.tachiredo.desktop

import kotlin.test.Test
import kotlin.test.assertEquals

class ShortcutsTest {
    @Test
    fun paletteFindsPagesSavedTitlesAndOffersSearch() {
        val library = listOf(Entry("a", "1", "Solo Leveling", saved = true), Entry("a", "2", "Solo Max"))
        assertEquals(listOf("Solo Leveling", "Search all sources for \"solo\""), commands("solo", library) {}.map { it.label })
        assertEquals("Library", commands("libr", library) {}.first().label)
    }
}
