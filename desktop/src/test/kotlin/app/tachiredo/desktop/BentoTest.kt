package app.tachiredo.desktop

import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals

class BentoTest {
    @Test
    fun countsReadsIntoTheirDays() {
        val today = LocalDate.of(2026, 12, 16)
        fun at(daysAgo: Long) = today.minusDays(daysAgo).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() + 1
        assertEquals(listOf(1, 0, 2), readsPerDay(listOf(at(0), at(0), at(2), at(9), 0L), today, 3, ZoneOffset.UTC))
        assertEquals(listOf(0, 0), readsPerDay(emptyList(), today, 2, ZoneOffset.UTC))
    }
}
