package app.tachiredo

import app.tachiredo.home.HomeSection
import app.tachiredo.home.HomeSections
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class HomeSectionsTest {

    @Test
    fun `order and hidden sections survive, new ones are appended`() {
        val sections = HomeSections.decode("-RISING,TOP_PICKS,gone")
        sections shouldBe listOf(
            HomeSection.RISING to false,
            HomeSection.TOP_PICKS to true,
            HomeSection.CONTINUE to true,
            HomeSection.FOR_YOU to true,
            HomeSection.COMPLETED to true,
        )
        HomeSections.decode(HomeSections.encode(sections)) shouldBe sections
    }
}
