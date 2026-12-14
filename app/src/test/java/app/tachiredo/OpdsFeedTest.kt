package app.tachiredo

import app.tachiredo.source.parseOpds
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class OpdsFeedTest {

    @Test
    fun `folders and archives are listed, other formats are not`() {
        val page = parseOpds(
            """<feed xmlns="http://www.w3.org/2005/Atom">
              <link rel="next" type="application/atom+xml" href="?page=2"/>
              <entry><title>Series</title><link type="application/atom+xml;profile=opds-catalog" href="s/1"/></entry>
              <entry><title>Book</title>
                <link rel="http://opds-spec.org/acquisition" type="application/x-cbz" href="/b.cbz"/></entry>
              <entry><title>Ebook</title>
                <link rel="http://opds-spec.org/acquisition" type="application/pdf" href="/b.pdf"/></entry>
            </feed>""",
            "https://host/opds/",
        )
        assertEquals(listOf("Series", "Book"), page.entries.map { it.title })
        assertEquals("https://host/opds/s/1", page.entries[0].feed)
        assertEquals("https://host/b.cbz", page.entries[1].file)
        assertEquals("https://host/opds/?page=2", page.next)
    }
}
