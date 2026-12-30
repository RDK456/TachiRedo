package app.tachiredo

import app.tachiredo.doctor.Replacement
import eu.kanade.presentation.reader.components.pageWindow
import eu.kanade.tachiyomi.util.chapter.endAtLatest
import eu.kanade.tachiyomi.util.chapter.oneEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.chapter.model.Chapter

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

    @Test
    fun `one release of each chapter, mixing groups`() {
        fun chapter(id: Long, number: Double, group: String, read: Boolean = false) =
            Chapter.create().copy(id = id, chapterNumber = number, scanlator = group, read = read)
        val all = listOf(
            chapter(1, 1.0, "A"),
            chapter(2, 1.0, "B"),
            chapter(3, 2.0, "A"),
            chapter(4, 2.0, "A"),
            chapter(5, 3.0, "B"),
            chapter(6, -1.0, "A"),
            chapter(7, -1.0, "B"),
        )
        // Group A has the most; B fills chapter 3; numberless ones all stay
        assertEquals(listOf(1L, 3L, 5L, 6L, 7L), all.oneEach().map { it.id }.map { if (it == 4L) 3L else it })
        assertEquals(2L, all.oneEach(preferred = "B").first().id)
        assertEquals(2L, listOf(all[0], chapter(2, 1.0, "B", read = true)).oneEach(preferred = "A").single().id)
        assertEquals(1L, all.oneEach(preferred = "B", keep = 1L).first().id)
    }

    @Test
    fun `the newest chapter is where reading ends`() {
        fun list(vararg n: Double) = n.mapIndexed { i, number -> Chapter.create().copy(id = i.toLong(), chapterNumber = number) }
        assertEquals(listOf(89.0, 90.0, 91.0), list(89.0, 91.0, 90.0).endAtLatest().map { it.chapterNumber })
        // A second season that counts from 1 again stays where it is
        assertEquals(listOf(89.0, 90.0, 1.0, 2.0), list(89.0, 90.0, 1.0, 2.0).endAtLatest().map { it.chapterNumber })
    }
}
