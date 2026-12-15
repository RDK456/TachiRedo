package app.tachiredo.doctor

/** What a title has: how many chapters, which whole chapter numbers, and the highest number. */
data class Reach(val chapters: Int, val numbers: Set<Int>, val latest: Double?) {
    companion object {
        /** From chapter numbers as the app stores them, where a negative one means unknown. */
        fun of(all: List<Double>): Reach {
            val known = all.filter { it >= 0 }
            return Reach(all.size, known.mapTo(HashSet()) { it.toInt() }, known.maxOrNull())
        }
    }
}

object Replacement {

    /** Spaces, punctuation and case differ between sites; letters and digits do not. */
    fun sameTitle(a: String, b: String): Boolean = key(a).let { it.isNotEmpty() && it == key(b) }

    fun key(title: String) = title.filter(Char::isLetterOrDigit).lowercase()

    /**
     * Whether [candidate] misses nothing that [current] has: every whole chapter number, and as high a number.
     * Parts and extras are numbered differently from site to site, so only whole numbers are matched one by one.
     * Where either side has no numbers, the count decides. Something with no chapters is never good enough.
     */
    fun reaches(candidate: Reach, current: Reach): Boolean {
        if (candidate.chapters == 0) return false
        if (current.numbers.isEmpty() || candidate.numbers.isEmpty()) return candidate.chapters >= current.chapters
        return candidate.numbers.containsAll(current.numbers) && candidate.latest!! >= current.latest!!
    }

    /** The complete candidate with the most chapters, the earlier one winning a tie; null if none is complete. */
    fun <T> best(candidates: List<Pair<T, Reach>>, current: Reach): T? = candidates
        .filter { reaches(it.second, current) }
        .maxWithOrNull(
            compareBy<Pair<T, Reach>> { it.second.numbers.size }
                .thenBy { it.second.latest ?: 0.0 }
                .thenBy { it.second.chapters }
                .thenByDescending { candidates.indexOf(it) },
        )
        ?.first
}
