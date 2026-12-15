package app.tachiredo

import app.tachiredo.track.ComicK
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ComickHidTest {

    @Test
    fun `a title's name survives being kept as a number`() {
        listOf("AAAAAAAA", "p3JtXq-_", "________").forEach { assertEquals(it, ComicK.hidOf(ComicK.idOf(it)!!)) }
        assertNull(ComicK.idOf("short"))
        assertNull(ComicK.idOf("has.dots"))
    }
}
