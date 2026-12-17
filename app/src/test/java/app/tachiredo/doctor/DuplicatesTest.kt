package app.tachiredo.doctor

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DuplicatesTest {
    private var next = 0L
    private fun c(title: String, vararg alt: String, ok: Boolean = true, chapters: Int = 10, read: Int = 0) =
        Candidate(++next, title, listOf(title) + alt, ok, chapters, read, emptySet())

    @Test
    fun `same title on two sources keeps the working one with more chapters`() {
        val a = c("Solo Leveling", chapters = 200)
        val b = c("Solo Leveling", chapters = 150)
        val found = Duplicates.groups(listOf(a, b, c("Other")))
        assertEquals(1, found.size)
        assertEquals(a.id, found[0].keep.id)
        assertEquals(listOf(b.id), found[0].drop.map { it.id })
    }

    @Test
    fun `a missing source loses even with more chapters`() {
        val gone = c("Tower of God", ok = false, chapters = 600)
        val works = c("Tower of God", chapters = 500)
        assertEquals(works.id, Duplicates.groups(listOf(gone, works))[0].keep.id)
    }

    @Test
    fun `an alternative name joins titles named differently, a short one does not`() {
        assertEquals(1, Duplicates.groups(listOf(c("Omniscient Reader", "Omniscient Reader's Viewpoint"), c("Omniscient Readers Viewpoint"))).size)
        assertTrue(Duplicates.groups(listOf(c("One", "Hero"), c("Two", "Hero"))).isEmpty())
    }

    @Test
    fun `three copies are one group and distinct titles give nothing`() {
        val three = Duplicates.groups(listOf(c("X Title Here"), c("X Title Here"), c("X title here!")))
        assertEquals(1, three.size)
        assertEquals(2, three[0].drop.size)
        assertTrue(Duplicates.groups(listOf(c("Alpha"), c("Beta"))).isEmpty())
    }
}
