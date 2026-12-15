package app.tachiredo

import app.tachiredo.doctor.CoverFixer
import app.tachiredo.doctor.LogEntry
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class CoverFixerTest {
    @Test
    fun `an entry is tried again only after a week`() {
        val day = 24 * 60 * 60 * 1000L
        val tried = mapOf(1L to 10 * day)
        assertEquals(true, CoverFixer.due(tried, 2L, 10 * day))
        assertEquals(false, CoverFixer.due(tried, 1L, 16 * day))
        assertEquals(true, CoverFixer.due(tried, 1L, 17 * day))
    }

    @Test
    fun `a log entry survives being stored`() {
        val list = listOf(LogEntry(5, "Cover fixed", "A title", "taken from the title's page"))
        val text = Json.encodeToString(ListSerializer(LogEntry.serializer()), list)
        assertEquals(list, Json.decodeFromString(ListSerializer(LogEntry.serializer()), text))
    }
}
