package app.tachiredo

import app.tachiredo.search.SourceRank
import app.tachiredo.search.Tally
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class SourceRankTest {

    @Test
    fun `proven sources beat untried ones, failing ones fall behind`() {
        val good = SourceRank.score(Tally(20, 20))
        val untried = SourceRank.score(null)
        val bad = SourceRank.score(Tally(0, 20))
        (good > untried).shouldBeTrue()
        (untried > bad).shouldBeTrue()
        (good > SourceRank.score(Tally(1, 1))).shouldBeTrue()
    }

    @Test
    fun `old history is halved`() {
        Tally(49, 49).add(true) shouldBe Tally(25, 25)
    }
}
