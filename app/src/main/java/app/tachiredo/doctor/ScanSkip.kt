package app.tachiredo.doctor

import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.manga.model.Manga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Titles the user wants left out of library scans. Kept by source and address, which outlast a restore. */
object ScanSkip {
    val entries: Preference<Set<String>>
        get() = Injekt.get<PreferenceStore>().getStringSet("tachiredo_scan_skip", emptySet())

    fun key(manga: Manga) = "${manga.source}|${manga.url}"

    fun add(manga: List<Manga>) = entries.set(entries.get() + manga.map(::key))
}
