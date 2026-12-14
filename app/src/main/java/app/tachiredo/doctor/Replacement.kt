package app.tachiredo.doctor

/** How far a title goes: its number of chapters and the highest chapter number, if known. */
data class Reach(val chapters: Int, val latest: Double?)

object Replacement {

    /** Spaces, punctuation and case differ between sites; letters and digits do not. */
    fun sameTitle(a: String, b: String): Boolean {
        val key = a.filter(Char::isLetterOrDigit).lowercase()
        return key.isNotEmpty() && key == b.filter(Char::isLetterOrDigit).lowercase()
    }

    /**
     * Whether [candidate] gets at least as far as [current]. By chapter number where both have one, as sources
     * split and repeat chapters differently; else by count. Something with no chapters is never good enough.
     */
    fun reaches(candidate: Reach, current: Reach): Boolean {
        if (candidate.chapters == 0) return false
        val wanted = current.latest?.takeIf { it > 0 }
        val found = candidate.latest?.takeIf { it > 0 }
        return if (wanted != null && found != null) found >= wanted else candidate.chapters >= current.chapters
    }

    /** The candidate that goes furthest, the earlier one winning a tie; null if none gets far enough. */
    fun <T> best(candidates: List<Pair<T, Reach>>, current: Reach): T? = candidates
        .filter { reaches(it.second, current) }
        .maxWithOrNull(
            compareBy<Pair<T, Reach>> { it.second.latest ?: 0.0 }.thenBy { it.second.chapters }
                .thenByDescending { candidates.indexOf(it) },
        )
        ?.first
}
