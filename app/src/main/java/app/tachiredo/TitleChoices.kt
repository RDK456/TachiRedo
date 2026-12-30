package app.tachiredo

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Small choices kept per title or per category. */
object TitleChoices {
    const val INCOGNITO_CATEGORIES = "tachiredo_incognito_categories"

    private fun set(name: String): Preference<Set<String>> = Injekt.get<PreferenceStore>().getStringSet(name, emptySet())

    /** Keyed by database id, which another device or a restore numbers differently: not backed up. */
    private fun local(name: String) = set(Preference.appStateKey(name))

    /** "mangaId\tgroup": the scanlator group to read where a chapter has several releases. */
    val groups get() = local("tachiredo_preferred_groups")

    /** "mangaId\tpages": how many pages at the start of a new chapter are passed over. */
    val skips get() = local("tachiredo_skip_pages")

    /** Every title lists each chapter number once. */
    val singleAll
        get() = Injekt.get<PreferenceStore>().getBoolean("tachiredo_one_per_chapter_all", false)

    /** Ids of titles set the other way from [singleAll]. */
    val singles get() = local("tachiredo_one_per_chapter")

    fun single(mangaId: Long) = singleAll.get() != ("$mangaId" in singles.get())

    fun setSingle(mangaId: Long, on: Boolean) =
        singles.set(if (on != singleAll.get()) singles.get() + "$mangaId" else singles.get() - "$mangaId")

    /** Ids of titles that stay at the top of the library. */
    val pinned get() = local("tachiredo_pinned_titles")

    /** Ids of categories whose titles are read without history or tracking. */
    val incognitoCategories get() = set(INCOGNITO_CATEGORIES)

    val quickRemove
        get() = Injekt.get<PreferenceStore>().getBoolean("tachiredo_quick_remove", false)

    val edgeBrightness
        get() = Injekt.get<PreferenceStore>().getBoolean("tachiredo_edge_brightness", false)

    val autoUpdateExtensions
        get() = Injekt.get<PreferenceStore>().getBoolean("tachiredo_auto_update_extensions", false)

    fun valueFor(all: Set<String>, id: Long): String? = all.firstOrNull { it.substringBefore('\t') == "$id" }?.substringAfter('\t')

    fun with(all: Set<String>, id: Long, value: String?): Set<String> {
        val kept = all.filterNot { it.substringBefore('\t') == "$id" }.toSet()
        return if (value.isNullOrEmpty()) kept else kept + "$id\t$value"
    }

    fun group(mangaId: Long) = valueFor(groups.get(), mangaId)

    fun skip(mangaId: Long) = valueFor(skips.get(), mangaId)?.toIntOrNull() ?: 0

    /** A title moved to another source is a new database entry: its choices go along. */
    fun move(from: Long, to: Long) {
        listOf(groups, skips).forEach { pref ->
            valueFor(pref.get(), from)?.let { pref.set(with(pref.get(), to, it)) }
        }
        setSingle(to, single(from))
        if ("$from" in pinned.get()) pinned.set(pinned.get() - "$from" + "$to")
    }

    /** Says when any title's answer to [single] may have changed. */
    fun singleChanges(): Flow<Unit> = combine(
        singles.changes().onStart { emit(singles.get()) },
        singleAll.changes().onStart { emit(singleAll.get()) },
    ) { _, _ -> }

    /** Pins them all, or unpins them when every one already is. */
    fun togglePin(ids: List<Long>) {
        val keys = ids.map(Long::toString).toSet()
        val all = pinned.get()
        pinned.set(if (all.containsAll(keys)) all - keys else all + keys)
    }
}
