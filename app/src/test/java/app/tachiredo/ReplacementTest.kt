package app.tachiredo

import app.tachiredo.doctor.Reach
import app.tachiredo.doctor.Replacement
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class ReplacementTest {

    private fun chapters(range: IntRange, vararg extra: Double) = Reach.of(range.map(Int::toDouble) + extra.toList())

    @Test
    fun `a replacement has the same title and no chapter missing`() {
        Replacement.sameTitle("The Good Student!", "the good-student") shouldBe true
        Replacement.sameTitle("The Good Student", "The Good Student 2") shouldBe false
        Replacement.sameTitle("!!", "??") shouldBe false

        val current = chapters(1..50, 10.5)
        val gap = Reach.of((1..60).filter { it != 7 }.map(Int::toDouble))
        Replacement.best(
            listOf("short" to chapters(1..49), "gap" to gap, "empty" to Reach.of(emptyList()), "same" to chapters(1..50)),
            current,
        ) shouldBe "same"
        Replacement.best(listOf("a" to chapters(1..60), "b" to chapters(1..61)), current) shouldBe "b"
        Replacement.best(listOf("first" to chapters(1..60), "second" to chapters(1..60)), current) shouldBe "first"
        Replacement.best(listOf("gap" to gap), current) shouldBe null
        // Never fetched: anything with chapters will do
        Replacement.reaches(chapters(1..1), Reach.of(emptyList())) shouldBe true
        // No numbers to compare: the count decides
        Replacement.reaches(Reach.of(listOf(-1.0, -1.0)), Reach.of(listOf(-1.0, -1.0, -1.0))) shouldBe false
    }
}
