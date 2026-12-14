package app.tachiredo

import app.tachiredo.doctor.Reach
import app.tachiredo.doctor.Replacement
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class ReplacementTest {

    @Test
    fun `a replacement has the same title and gets at least as far`() {
        Replacement.sameTitle("The Good Student!", "the good-student") shouldBe true
        Replacement.sameTitle("The Good Student", "The Good Student 2") shouldBe false
        Replacement.sameTitle("!!", "??") shouldBe false

        val current = Reach(chapters = 57, latest = 50.0)
        Replacement.best(
            listOf("short" to Reach(90, 49.0), "empty" to Reach(0, null), "same" to Reach(50, 50.0)),
            current,
        ) shouldBe "same"
        Replacement.best(listOf("a" to Reach(60, 61.0), "b" to Reach(70, 61.0)), current) shouldBe "b"
        Replacement.best(listOf("first" to Reach(60, 61.0), "second" to Reach(60, 61.0)), current) shouldBe "first"
        Replacement.best(listOf("short" to Reach(10, 10.0)), current) shouldBe null
        // Never fetched: anything with chapters will do
        Replacement.reaches(Reach(1, 1.0), Reach(0, null)) shouldBe true
    }
}
