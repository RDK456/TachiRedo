package app.tachiredo.source

import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.extension.ExtensionManager
import eu.kanade.tachiyomi.source.online.HttpSource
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
        .filter { it.isNsfw }
        .flatMap { extension -> extension.sources.map { it.id } }
    return (builtIn + extensions).toSet()
}
