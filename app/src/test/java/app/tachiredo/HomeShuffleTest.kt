package app.tachiredo

import app.tachiredo.home.HomeShuffle
import io.kotest.matchers.collections.shouldBeUnique
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.jupiter.api.Test

class HomeShuffleTest {

    @Test
    fun `draws from the best only, the same within one opening and differently in another`() {
        val titles = (1..100).toList()
        val first = HomeShuffle.draw(titles, 12, from = 60, seed = 1)

        first.size shouldBe 12
        first.shouldBeUnique()
        first.all { it <= 60 } shouldBe true
        HomeShuffle.draw(titles, 12, from = 60, seed = 1) shouldBe first
        HomeShuffle.draw(titles, 12, from = 60, seed = 2) shouldNotBe first
        HomeShuffle.draw(listOf(1, 2), 12, seed = 1).sorted() shouldBe listOf(1, 2)
    }
}
