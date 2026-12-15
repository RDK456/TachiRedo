package app.tachiredo.doctor

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.presentation.util.relativeTimeSpanString
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Serializable
data class LogEntry(val at: Long, val kind: String, val title: String, val detail: String = "")

/** What scanning, fixing, cover repair and tracking did, newest last in storage, kept to the latest few hundred. */
object ActivityLog {
    private const val KEEP = 500
    private val serializer = ListSerializer(LogEntry.serializer())
    private val preference by lazy {
        Injekt.get<PreferenceStore>().getString(Preference.appStateKey("tachiredo_activity_log"), "[]")
    }

    private fun decode(text: String) = runCatching { Json.decodeFromString(serializer, text) }.getOrDefault(emptyList())

    val entries: Flow<List<LogEntry>> get() = preference.changes().map { decode(it).asReversed() }

    @Synchronized
    fun add(kind: String, title: String, detail: String = "") {
        // A log line must never fail the work it describes
        runCatching {
            val all = decode(preference.get()) + LogEntry(System.currentTimeMillis(), kind, title, detail)
            preference.set(Json.encodeToString(serializer, all.takeLast(KEEP)))
        }
    }

    fun clear() = preference.set("[]")
}

class ActivityLogScreen : Screen() {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val entries by ActivityLog.entries.collectAsState(emptyList())
        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(KMR.strings.tachiredo_log),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                    actions = {
                        if (entries.isNotEmpty()) {
                            TextButton(onClick = ActivityLog::clear) { Text(stringResource(KMR.strings.tachiredo_log_clear)) }
                        }
                    },
                )
            },
        ) { padding ->
            if (entries.isEmpty()) {
                Text(stringResource(KMR.strings.tachiredo_log_empty), Modifier.padding(padding).padding(24.dp))
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = padding.calculateTopPadding() + 8.dp,
                        bottom = 24.dp,
                    ),
                ) {
                    items(entries) { entry ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            Text(entry.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                            Text(
                                listOf(entry.kind, entry.detail).filter { it.isNotEmpty() }.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                relativeTimeSpanString(entry.at),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline,
                            )
                        }
                    }
                }
            }
        }
    }
}
