package app.tachiredo

import app.tachiredo.source.kotatsuId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.koitharu.kotatsu.parsers.DirectParsersAccess
import org.koitharu.kotatsu.parsers.core.ParsersBundleImpl

class KotatsuSourcesTest {

    @OptIn(DirectParsersAccess::class)
    @Test
    fun `every built-in source gets its own stable id`() {
        val sources = ParsersBundleImpl.sources
        assertTrue(sources.size > 800, "only ${sources.size} sources")
        assertEquals(sources.size, sources.map { kotatsuId(it.name) }.toSet().size)
        // The library is keyed on these: a change here orphans every saved title
        assertEquals(4995149352703776621L, kotatsuId("MANGADEX"))
    }
}
