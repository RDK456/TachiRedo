package eu.kanade.domain.source.interactor

import app.tachiredo.source.adultSourceIds
import app.tachiredo.source.isAdultTitle
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.source.isIncognitoModeEnabled
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import tachiyomi.domain.source.service.SourceManager

class GetIncognitoState(
    private val basePreferences: BasePreferences,
    private val sourcePreferences: SourcePreferences,
    private val sourceManager: SourceManager,
) {
    fun await(sourceId: Long?, genres: List<String>? = null): Boolean {
        if (basePreferences.incognitoMode.get()) return true
        if (sourceId == null) return false
        if (sourcePreferences.incognitoAdult.get() && isAdultTitle(sourceId, genres)) return true
        // KMK -->
        return sourceManager.get(sourceId)?.isIncognitoModeEnabled() == true
        // KMK <--
    }

    fun subscribe(sourceId: Long?): Flow<Boolean> {
        if (sourceId == null) return basePreferences.incognitoMode.changes()

        return combine(
            basePreferences.incognitoMode.changes(),
            sourcePreferences.incognitoExtensions.changes(),
            sourcePreferences.incognitoAdult.changes(),
        ) { incognito, incognitoExtensions, adult ->
            // KMK -->
            incognito || (adult && sourceId in adultSourceIds()) ||
                sourceManager.get(sourceId)?.isIncognitoModeEnabled(incognitoExtensions) == true
            // KMK <--
        }
            .distinctUntilChanged()
    }
}
