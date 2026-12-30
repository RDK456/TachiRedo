package app.tachiredo.source

import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.tachiyomi.extension.ExtensionManager
import eu.kanade.tachiyomi.source.online.HttpSource
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Whether 18+ sources are to stay out of search and the source list, by the chip or the older content setting. */
fun SourcePreferences.hidesAdult(): Boolean = hideAdultSources.get() || !showNsfwSource.get()

/** Ids of the 18+ sources: built-in adult catalogues and every source of an extension marked so. */
fun adultSourceIds(): Set<Long> {
    val builtIn = Injekt.get<SourceManager>().getVisibleOnlineSources()
        .filter { it is KotatsuSource && it.isAdult }
        .map(HttpSource::id)
    val extensions = Injekt.get<ExtensionManager>().installedExtensionsFlow.value
        // A mixed source stays: its 18+ titles are still known by their genres
        .filter { it.isNsfw && !it.isMixed }
        .flatMap { extension -> extension.sources.map { it.id } }
    return (builtIn + extensions).toSet()
}

private val ADULT_GENRES = setOf("hentai", "adult", "18+", "pornhwa", "erotica")

fun hasAdultGenre(genres: List<String>?) = genres.orEmpty().any { it.trim().lowercase() in ADULT_GENRES }

/** A title is 18+ by its own genres or by the source it comes from. */
fun isAdultTitle(sourceId: Long, genres: List<String>?) = hasAdultGenre(genres) || sourceId in adultSourceIds()

/** Whether this title is to be left out of lists and results, because 18+ is hidden. */
fun Manga.hiddenAsAdult(): Boolean =
    Injekt.get<SourcePreferences>().hidesAdult() && isAdultTitle(source, genre)

/** Whether this title is to be kept off the tracking services. */
fun skipsTracking(manga: Manga): Boolean =
    Injekt.get<TrackPreferences>().skipAdultTracking.get() && isAdultTitle(manga.source, manga.genre)
