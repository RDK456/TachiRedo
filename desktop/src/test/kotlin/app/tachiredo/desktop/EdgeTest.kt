package app.tachiredo.desktop

import java.awt.image.BufferedImage
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The inputs nobody means to give: empty, tiny, huge, broken. */
class EdgeTest {
    @Test
    fun bubbleSearchSurvivesTinyAndStripPictures() {
        listOf(1 to 1, 2 to 5000, 5000 to 2, 401 to 1).forEach { (w, h) ->
            val image = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
            listOf(0f to 0f, -50f to -50f, w * 2f to h * 2f, w / 2f to h / 2f).forEach { (x, y) -> bubbleAt(image, x, y) }
        }
    }

    @Test
    fun quoteCardTakesAnyTextAndShape() {
        val word = "a".repeat(3000)
        listOf("", "   ", word, "line\nline\n\nline", "日本語のセリフ").forEach { quote ->
            listOf(1 to 1, 800 to 20000, 20000 to 30).forEach { (w, h) ->
                val card = quoteImage(BufferedImage(w, h, BufferedImage.TYPE_INT_RGB), quote, "")
                assertEquals(1080, card.width)
                assertTrue(card.height > 0)
            }
        }
    }

    @Test
    fun linksFromStrangersNeverThrow() {
        listOf("", "tachiredo://read?", "tachiredo://read?t=%ZZ&n=1", "tachiredo://read?t=a&n=NaN&p=-9", "tachiredo://read?&&&", "tachiredo://read?t=a&n=1&p=999999999999")
            .forEach { ReadLink.parse(it)?.let { link -> assertTrue(link.page >= 0) } }
    }

    @Test
    fun randomBytesAreNeverTakenForAnUnlockedFile() {
        val random = Random(7)
        repeat(8) {
            val junk = "TRENC1".toByteArray() + random.nextBytes(random.nextInt(0, 80))
            assertTrue(runCatching { SyncCrypto.open(junk, "pw") }.isFailure)
        }
    }

    @Test
    fun glossaryWithRegexCharactersIsPlainText() {
        assertEquals("x (.*) y", Glossary.apply("x z y", "z = (.*)"))
        assertEquals("ok", Glossary.apply("a+b", "a+b = ok"))
        assertEquals("same", Glossary.apply("same", "=\n==\n = \nonlyleft ="))
    }

    @Test
    fun vaultWithUnknownKeysAndEmptyLibrary() {
        assertEquals(emptyList(), Vault.visible(emptyList(), setOf("gone"), open = false))
        assertTrue(!pinMatches("1234", ":"))
        assertTrue(!pinMatches("", "no-colon"))
    }

    @Test
    fun paceNeverLeavesItsRange() {
        val pace = Pace()
        val random = Random(3)
        var now = 0L
        repeat(5000) {
            now += random.nextLong(-5000, 200_000)
            assertTrue(pace.ahead(now) in 5..15)
        }
    }

    @Test
    fun otherDeviceOfferNeedsARealPage() {
        val e = Entry("S", "/m", "T").copy(lastChapter = "/c", page = -1)
        assertNull(otherDevicePage(e, "/c", emptySet(), 10))
        assertNull(otherDevicePage(e.copy(page = 10), "/c", emptySet(), 10))
        assertNull(otherDevicePage(e.copy(page = 3), "/c", emptySet(), 0))
    }

    @Test
    fun brokenLookupAnswers() {
        listOf("{}", """{"data":null}""", """{"data":{"Media":{"characters":{"edges":[{}]}}}}""").forEach {
            assertEquals(emptyList(), Lookups.parseCharacters(it))
        }
        assertNull(Lookups.parseAnime("""{"anime":{"end":""}}"""))
    }
}
