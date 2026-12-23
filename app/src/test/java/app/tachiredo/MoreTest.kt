package app.tachiredo

import app.tachiredo.doctor.Replacement
import eu.kanade.presentation.reader.components.pageWindow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MoreTest {
    @Test
    fun `a near name is one spelling apart, not another series`() {
        assertTrue(Replacement.looksLike(listOf("Omniscient Reader's Viewpoint"), listOf("Omniscient Readers Viewpoints")))
        assertFalse(Replacement.looksLike(listOf("Solo Leveling"), listOf("Solo Farming in the Tower")))
        assertFalse(Replacement.looksLike(listOf("Hero"), listOf("Heros")))
    }

    @Test
    fun `volumes are told from chapters by their names`() {
        assertTrue(Volumes.only(listOf("Vol. 1", "Volume 2: Rain", "vol.3")))
        assertFalse(Volumes.only(listOf("Vol. 1 Chapter 4")))
        assertFalse(Volumes.only(listOf("Vol. 1", "Chapter 2")))
        assertFalse(Volumes.only(emptyList()))
    }

    @Test
    fun `a title choice replaces its earlier one only`() {
        val all = TitleChoices.with(TitleChoices.with(emptySet(), 1, "A"), 11, "B")
        val changed = TitleChoices.with(all, 1, "C")
        assertEquals("C", TitleChoices.valueFor(changed, 1))
        assertEquals("B", TitleChoices.valueFor(changed, 11))
        assertEquals(null, TitleChoices.valueFor(TitleChoices.with(changed, 1, null), 1))
    }

    @Test
    fun `the slider window covers the page being read`() {
        assertEquals(1..150, pageWindow(150, 150))
        assertEquals(1..100, pageWindow(100, 450))
        assertEquals(101..200, pageWindow(101, 450))
        assertEquals(401..450, pageWindow(450, 450))
        assertTrue(401 in pageWindow(401, 401))
    }

    @Test
    fun `a chapter name replaces the earlier one and blank removes it`() {
        val one = ChapterNames.with(emptySet(), "/c/1", "First")
        val two = ChapterNames.with(one, "/c/1", " Second ")
        assertEquals(mapOf("/c/1" to "Second"), ChapterNames.of(two))
        assertEquals(emptySet<String>(), ChapterNames.with(two, "/c/1", ""))
    }
}
