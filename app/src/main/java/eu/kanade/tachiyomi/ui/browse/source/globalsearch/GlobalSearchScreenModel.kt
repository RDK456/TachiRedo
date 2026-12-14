package eu.kanade.tachiyomi.ui.browse.source.globalsearch

import eu.kanade.tachiyomi.source.Source

class GlobalSearchScreenModel(
    initialQuery: String = "",
    initialExtensionFilter: String? = null,
) : SearchScreenModel(State(searchQuery = initialQuery)) {

    init {
        extensionFilter = initialExtensionFilter
        // KMK -->
        // Before the first search: with nothing pinned, "pinned only" would search no source at all
        shouldPinnedSourcesHidden()
        // KMK <--
        if (initialQuery.isNotBlank() || !initialExtensionFilter.isNullOrBlank()) {
            if (extensionFilter != null) {
                // we're going to use custom extension filter instead
                setSourceFilter(SourceFilter.All)
            }
            search()
        }
    }

    override fun getEnabledSources(): List<Source> {
        return super.getEnabledSources()
            .filter {
                state.value.sourceFilter != SourceFilter.PinnedOnly || /* KMK --> */ it.isPinned /* KMK <-- */
            }
    }
}
