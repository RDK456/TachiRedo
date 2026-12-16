package app.tachiredo.desktop

import kotlin.test.Test
import kotlin.test.assertEquals

class NicheTest {
    @Test
    fun glossaryReplacesWholeWords() {
        assertEquals("Seong wears Sunglasses", Glossary.apply("sung wears Sunglasses", "Sung = Seong"))
        assertEquals("as is", Glossary.apply("as is", ""))
    }

    @Test
    fun linesBecomeBlocks() {
        val lines = listOf(
            TextLine(100, 100, 200, 20, "I am"), TextLine(110, 126, 180, 20, "here"),
            TextLine(600, 900, 150, 20, "Run!"),
        )
        assertEquals(listOf(TextLine(100, 100, 200, 46, "I am here"), TextLine(600, 900, 150, 20, "Run!")), blocks(lines))
    }

    @Test
    fun readsTheLinesWindowsReports() {
        assertEquals(listOf(TextLine(1, 2, 3, 4, "a b")), parseLines("1\t2\t3\t4\ta b\nnonsense\n"))
    }
}
