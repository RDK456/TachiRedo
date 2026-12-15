package app.tachiredo.desktop

import androidx.compose.runtime.mutableStateListOf
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class LogEntry(val at: Long, val kind: String, val title: String, val detail: String = "")

/** What scanning, fixing, cover repair and tracking did, kept to the latest few hundred, newest first. */
object Log {
    private const val KEEP = 500
    private val serializer = ListSerializer(LogEntry.serializer())
    private val file get() = File(Store.dataDir(), "log.json")

    val entries = mutableStateListOf<LogEntry>().also { list ->
        runCatching { list.addAll(Json.decodeFromString(serializer, file.readText())) }
    }

    @Synchronized
    fun add(kind: String, title: String, detail: String = "") {
        // A log line must never fail the work it describes
        runCatching {
            entries.add(0, LogEntry(System.currentTimeMillis(), kind, title, detail))
            while (entries.size > KEEP) entries.removeAt(entries.lastIndex)
            file.parentFile.mkdirs()
            file.writeText(Json.encodeToString(serializer, entries.toList()))
        }
    }

    fun clear() {
        entries.clear()
        runCatching { file.delete() }
    }
}
