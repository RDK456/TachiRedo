package app.tachiredo

import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Names the user gave to chapters. A source sends its own name again on every update, so they are kept apart. */
object ChapterNames {
    val entries: Preference<Set<String>>
        get() = Injekt.get<PreferenceStore>().getStringSet("tachiredo_chapter_names", emptySet())

    /** Sources reuse short paths such as "/chapter/1", so the source is part of the key. */
    fun key(sourceId: Long, url: String) = "$sourceId|$url"

    /** The set with [name] as the name of the chapter at [url]; a blank name takes the user's one away. */
    fun with(all: Set<String>, url: String, name: String): Set<String> {
        val kept = all.filterNot { it.substringBefore('\t') == url }.toSet()
        return if (name.isBlank()) kept else kept + "$url\t${name.trim()}"
    }

    fun of(all: Set<String>): Map<String, String> = all.associate { it.substringBefore('\t') to it.substringAfter('\t') }
}
