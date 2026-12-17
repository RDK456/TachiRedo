package app.tachiredo.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DuplicatesTest {
    private fun c(key: String, vararg names: String, ok: Boolean = true, chapters: Int = 10, read: Int = 0, cats: Set<String> = emptySet()) =
        Candidate(key, names.toList(), ok, chapters, read, cats)

    @Test
    fun `same title on two sources keeps the working one with more chapters`() {
        val found = Duplicates.groups(listOf(c("a|1", "Solo Leveling", chapters = 200), c("b|1", "Solo Leveling", chapters = 150), c("c|1", "Other")))
        assertEquals(1, found.size)
        assertEquals("a|1", found[0].keep.key)
        assertEquals(listOf("b|1"), found[0].drop.map { it.key })
    }

    @Test
    fun `a missing source loses even with more chapters`() {
        val found = Duplicates.groups(listOf(c("a|1", "Tower of God", ok = false, chapters = 600), c("b|1", "Tower of God", chapters = 500)))
        assertEquals("b|1", found[0].keep.key)
    }

    @Test
    fun `an alternative name joins two titles named differently`() {
        val found = Duplicates.groups(listOf(c("a|1", "Omniscient Reader", "Omniscient Reader's Viewpoint"), c("b|1", "Omniscient Readers Viewpoint")))
        assertEquals(1, found.size)
    }

    @Test
    fun `a short alternative name alone does not join titles, and three copies form one group`() {
        assertTrue(Duplicates.groups(listOf(c("a|1", "One", "Hero"), c("b|1", "Two", "Hero"))).isEmpty())
        val three = Duplicates.groups(listOf(c("a|1", "X Title Here"), c("b|1", "X Title Here"), c("c|1", "X title here!")))
        assertEquals(1, three.size)
        assertEquals(2, three[0].drop.size)
    }

    @Test
    fun `no duplicates gives nothing`() {
        assertTrue(Duplicates.groups(listOf(c("a|1", "Alpha"), c("b|1", "Beta"))).isEmpty())
    }

    @Test
    fun `applying removes the extra from the library and gives the kept one its categories`() {
        val store = Store(java.io.File.createTempFile("dup", ".json").apply { delete() })
        store.replace(listOf(
            Entry("A", "/1", "Same Series", saved = true, categories = setOf("Reading")),
            Entry("B", "/1", "Same Series", saved = true, categories = setOf("Favourites")),
            Entry("C", "/1", "Different", saved = true),
        ))
        val keep = c("A|/1", "Same Series", chapters = 50, cats = setOf("Reading"))
        val drop = c("B|/1", "Same Series", chapters = 10, cats = setOf("Favourites"))
        val removed = Duplicates.apply(store, listOf(DuplicateGroup(keep, listOf(drop))), setOf("B|/1"))
        assertEquals(1, removed)
        val a = store.entries.first { it.key == "A|/1" }
        assertEquals(setOf("Reading", "Favourites"), a.categories)
        assertTrue(a.saved)
        val b = store.entries.first { it.key == "B|/1" }
        assertTrue(!b.saved && b.removed)
        assertTrue(store.entries.first { it.key == "C|/1" }.saved)
    }
}
