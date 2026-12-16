package app.tachiredo.home

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneOffset

class PaperHomeTest {
    @Test
    fun countsReadsIntoTheirDays() {
        val today = LocalDate.of(2026, 12, 16)
        fun at(daysAgo: Long) = today.minusDays(daysAgo).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() + 1
        assertEquals(listOf(1, 0, 2), readsPerDay(listOf(at(0), at(0), at(2), at(9), 0L), today, 3, ZoneOffset.UTC))
    }
}
