package app.tachiredo.explore

/** A title that could be suggested: which source it came from, and its genres. */
data class Candidate<T>(val item: T, val source: Long, val title: String, val genres: List<String>)

/** Ranking of suggestions, on the device only, from the genres of what is in the library. */
object TasteRanking {

    private const val MAX_PER_SOURCE = 12
    private const val MAX_RESULTS = 60

    /** Each genre's share of the library, the most common first. */
    fun taste(library: List<List<String>>, limit: Int = 8): Map<String, Double> {
        if (library.isEmpty()) return emptyMap()
        return library.flatMap { genres -> genres.map(::key).distinct() }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(limit)
            .associate { it.key to it.value.toDouble() / library.size }
    }

    /**
     * Each source's best match in turn, leaving out what is already owned (by [title][Candidate.title]).
     */
    fun <T> rank(candidates: List<Candidate<T>>, taste: Map<String, Double>, owned: Set<String>): List<T> {
        val ownedKeys = owned.mapTo(HashSet(), ::key)
        val perSource = candidates
            .filter { key(it.title) !in ownedKeys }
            .distinctBy { key(it.title) }
            .sortedByDescending { candidate -> candidate.genres.map(::key).distinct().sumOf { taste[it] ?: 0.0 } }
            .groupBy { it.source }
            .values
            .map { it.take(MAX_PER_SOURCE) }
        // One from each source in turn, so the first screenful is a mix: manga, manhwa, whatever each carries
        return (0 until MAX_PER_SOURCE)
            .flatMap { turn -> perSource.mapNotNull { it.getOrNull(turn) } }
            .take(MAX_RESULTS)
            .map { it.item }
    }

    private fun key(text: String) = text.trim().lowercase()
}
