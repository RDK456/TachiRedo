package app.tachiredo.search

import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.math.sqrt

/** How often each source has answered a search on this device, after Kotatsu-Redo's source ranking. */
object SourceRank {

    private const val PRIOR = 0.5
    private const val PIVOT = 10.0

    /** Big catalogues that answer quickly: asked first while there is nothing learnt about the others. */
    val WELL_STOCKED = listOf("MangaDex", "Weeb Central", "ComicK", "MangaBuddy", "MangaKatana")

    private val serializer = MapSerializer(Long.serializer(), Tally.serializer())

    private val preference by lazy {
        Injekt.get<PreferenceStore>()
            .getString(Preference.appStateKey("tachiredo_source_rank"), "{}")
    }

    fun load(): Map<Long, Tally> =
        runCatching { Json.decodeFromString(serializer, preference.get()) }.getOrDefault(emptyMap())

    /** Adds one search's outcomes: true where the source answered. */
    fun record(outcomes: Map<Long, Boolean>) {
        // Ranking is a nicety: failing to store it must never fail the search that is still delivering results
        runCatching {
            val tallies = load().toMutableMap()
            outcomes.forEach { (id, ok) -> tallies[id] = (tallies[id] ?: Tally()).add(ok) }
            preference.set(Json.encodeToString(serializer, tallies))
        }
    }

    /**
     * Wilson lower bound of the success rate, blended with a middling prior while there is little to go on,
     * so an untried source is neither trusted nor written off.
     */
    fun score(tally: Tally?): Double {
        val total = tally?.total ?: 0
        if (total <= 0) return PRIOR
        val z = 1.96
        val p = tally!!.ok.toDouble() / total
        val bound = (p + z * z / (2 * total) - z * sqrt((p * (1 - p) + z * z / (4 * total)) / total)) /
            (1 + z * z / total)
        val confidence = total / (total + PIVOT)
        return bound * confidence + PRIOR * (1 - confidence)
    }
}
