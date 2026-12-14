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
     * The best matches first, leaving out what is already owned (by [title][Candidate.title]) and keeping one
     * source from filling the list.
     */
    fun <T> rank(candidates: List<Candidate<T>>, taste: Map<String, Double>, owned: Set<String>): List<T> {
        val ownedKeys = owned.mapTo(HashSet(), ::key)
        val taken = HashMap<Long, Int>()
        return candidates
            .filter { key(it.title) !in ownedKeys }
            .distinctBy { key(it.title) }
            .sortedByDescending { candidate -> candidate.genres.map(::key).distinct().sumOf { taste[it] ?: 0.0 } }
            .filter { (taken.merge(it.source, 1, Int::plus) ?: 1) <= MAX_PER_SOURCE }
            .take(MAX_RESULTS)
            .map { it.item }
    }

    private fun key(text: String) = text.trim().lowercase()
}
