package app.tachiredo.desktop

import app.tachiredo.shared.Charts
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class ChartsTest {
    @Test
    fun takesTheEnglishNameAndSkipsTitlesWithoutCover() {
        val body = """{"data":{"Page":{"media":[
            {"title":{"english":"Solo Leveling","romaji":"Na Honjaman Level Up"},"coverImage":{"large":"https://x/1.jpg"}},
            {"title":{"english":null,"romaji":"Geomsin"},"coverImage":{"large":"https://x/2.jpg"}},
            {"title":{"english":"No cover","romaji":null},"coverImage":{"large":null}}]}}}"""
        assertEquals(listOf("Solo Leveling", "Geomsin"), Charts.parse(body).map { it.name })
    }

    @Test
    fun asksPerCountryAndOnlyNewHasAStartDate() {
        val day = LocalDate.of(2027, 1, 2)
        assertContains(Charts.question(Charts.Kind.MANHWA, Charts.Shelf.NEW, day), "countryOfOrigin:KR,sort:POPULARITY_DESC,startDate_greater:20260102")
        assertFalse("startDate" in Charts.question(Charts.Kind.MANHUA, Charts.Shelf.COMPLETED, day))
    }
}
