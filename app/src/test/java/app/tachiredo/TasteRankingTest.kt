package app.tachiredo

import app.tachiredo.explore.Candidate
import app.tachiredo.explore.TasteRanking
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class TasteRankingTest {

    @Test
    fun `favourite genres come first and owned titles are left out`() {
        val taste = TasteRanking.taste(listOf(listOf("Action", "Drama"), listOf("action")))
        taste["action"] shouldBe 1.0
        taste["drama"] shouldBe 0.5

        val ranked = TasteRanking.rank(
            listOf(
                Candidate("romance", 1, "Romance", listOf("Romance")),
                Candidate("drama", 1, "Drama one", listOf("Drama")),
                Candidate("action", 2, "Action one", listOf("ACTION")),
                Candidate("owned", 2, "Mine", listOf("Action")),
            ),
            taste,
            owned = setOf("mine"),
        )
        ranked shouldBe listOf("action", "drama", "romance")
    }
}
