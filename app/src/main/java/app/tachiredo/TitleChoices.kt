package app.tachiredo

import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Small choices kept per title or per category. */
object TitleChoices {
    private fun set(name: String): Preference<Set<String>> = Injekt.get<PreferenceStore>().getStringSet(name, emptySet())

    /** "mangaId\tgroup": the scanlator group to read where a chapter has several releases. */
    val groups get() = set("tachiredo_preferred_groups")

    /** "mangaId\tpages": how many pages at the start of a new chapter are passed over. */
    val skips get() = set("tachiredo_skip_pages")

    /** Ids of titles that stay at the top of the library. */
    val pinned get() = set("tachiredo_pinned_titles")

    /** Ids of categories whose titles are read without history or tracking. */
    val incognitoCategories get() = set("tachiredo_incognito_categories")

    val autoUpdateExtensions
        get() = Injekt.get<PreferenceStore>().getBoolean("tachiredo_auto_update_extensions", false)

    fun valueFor(all: Set<String>, id: Long): String? = all.firstOrNull { it.substringBefore('\t') == "$id" }?.substringAfter('\t')

    fun with(all: Set<String>, id: Long, value: String?): Set<String> {
        val kept = all.filterNot { it.substringBefore('\t') == "$id" }.toSet()
        return if (value.isNullOrEmpty()) kept else kept + "$id\t$value"
    }

    fun group(mangaId: Long) = valueFor(groups.get(), mangaId)

    fun skip(mangaId: Long) = valueFor(skips.get(), mangaId)?.toIntOrNull() ?: 0

    /** Pins them all, or unpins them when every one already is. */
    fun togglePin(ids: List<Long>) {
        val keys = ids.map(Long::toString).toSet()
        val all = pinned.get()
        pinned.set(if (all.containsAll(keys)) all - keys else all + keys)
    }
}
