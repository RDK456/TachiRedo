package app.tachiredo.source

import eu.kanade.domain.source.service.SourcePreferences
import org.koitharu.kotatsu.parsers.model.ParserMangaSource
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.getAndSet

/** The built-in sources coming from the Kotatsu parser library. */
object KotatsuSources {

    val all: List<KotatsuSource> by lazy { readable().map(::KotatsuSource) }

    private fun readable(): List<ParserMangaSource> = KotatsuContext.parsers.sources.filter { !it.isBroken }

    /** Every source is on unless switched off. Earlier builds switched most off: that is undone once. */
    fun enableOnce(preferences: SourcePreferences, store: PreferenceStore) {
        val seen = store.getStringSet(Preference.appStateKey("tachiredo_seen_sources"), emptySet())
        val hidden = seen.get()
        if (hidden.isEmpty()) return
        preferences.disabledSources.getAndSet { it - hidden }
        seen.delete()
    }
}
