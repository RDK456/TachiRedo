package app.tachiredo.source

import eu.kanade.domain.source.service.SourcePreferences
import org.koitharu.kotatsu.parsers.model.ParserMangaSource
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.getAndSet

/** The built-in sources coming from the Kotatsu parser library. */
object KotatsuSources {

    /** Switched on out of the box; the rest are opted into from the source filter screen. */
    private val DEFAULT_ENABLED = setOf("MANGADEX", "MANGAPLUSPARSER_EN", "WEEBCENTRAL")

    val all: List<KotatsuSource> by lazy { readable().map(::KotatsuSource) }

    private fun readable(): List<ParserMangaSource> = KotatsuContext.parsers.sources.filter { !it.isBroken }

    /** Hundreds of sources must not all join global search at once: start new ones disabled. */
    fun disableUnseen(preferences: SourcePreferences, store: PreferenceStore) {
        val seen = store.getStringSet(Preference.appStateKey("tachiredo_seen_sources"), emptySet())
        val new = readable().associateBy { kotatsuId(it.name).toString() } - seen.get()
        if (new.isEmpty()) return
        preferences.disabledSources.getAndSet { disabled ->
            disabled + new.filterValues { it.name !in DEFAULT_ENABLED }.keys
        }
        seen.getAndSet { it + new.keys }
    }
}
