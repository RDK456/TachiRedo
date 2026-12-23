package app.tachiredo

import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Titles released as whole volumes: their number is told to AniList and MyAnimeList as volumes read, not chapters. */
object Volumes {
    private val VOLUME_ONLY = Regex("^\\s*(volume|vol\\.?|tome)\\s*\\d+(\\.\\d+)?\\s*([:\\-].*)?$", RegexOption.IGNORE_CASE)
    private val CHAPTER = Regex("\\b(chapter|chap|ch|episode|ep)\\b", RegexOption.IGNORE_CASE)

    /** Every name is a volume number with no chapter in it. */
    fun only(names: List<String>): Boolean =
        names.isNotEmpty() && names.all { VOLUME_ONLY.matches(it) && !CHAPTER.containsMatchIn(it) }

    val enabled
        get() = Injekt.get<PreferenceStore>().getBoolean("tachiredo_volume_tracking", false)

    private val entries
        get() = Injekt.get<PreferenceStore>().getStringSet("tachiredo_volume_tracks", emptySet())

    fun mark(trackerId: Long, remoteId: Long, volumes: Boolean) {
        val key = "$trackerId:$remoteId"
        val all = entries.get()
        if ((key in all) != volumes) entries.set(if (volumes) all + key else all - key)
    }

    fun counts(trackerId: Long, remoteId: Long) = enabled.get() && "$trackerId:$remoteId" in entries.get()
}
