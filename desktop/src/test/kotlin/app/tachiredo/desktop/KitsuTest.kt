package app.tachiredo.desktop

import app.tachiredo.shared.Kitsu
import kotlin.test.Test
import kotlin.test.assertEquals

class KitsuTest {
    @Test
    fun readsTitlesAndLeavesOutAdultOnes() {
        fun one(name: String, rating: String) =
            """{"attributes":{"canonicalTitle":"$name","ageRating":$rating,"posterImage":{"small":"https://x/$name.jpg"}}}"""
        val body = """{"data":[${one("A", "null")},${one("B", "\"R18\"")},${one("C", "\"PG\"")}]}"""
        assertEquals(listOf("A", "C"), Kitsu.parse(body).map { it.name })
    }
}
