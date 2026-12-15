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

    /** The names a title goes by: its own, and the alternatives its source listed (stored in the entry's memo). */
    fun names(title: String, memo: kotlinx.serialization.json.JsonObject): List<String> {
        val alternatives = (memo["altTitles"] as? kotlinx.serialization.json.JsonArray).orEmpty()
            .mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
        return (listOf(title) + alternatives).distinctBy(::key).filter { key(it).isNotEmpty() }
    }

    /**
     * Whether two names lists have a name in common. A title's own name may be short; an alternative name must have
     * five letters or digits, since "Hero" or "Wolf" on its own names a hundred different series.
     */
    fun shareName(a: List<String>, b: List<String>): Boolean {
        fun keys(all: List<String>) = all.mapIndexedNotNull { i, n -> key(n).takeIf { i == 0 || it.length >= 5 } }.toSet()
        return keys(a).any { it in keys(b) }
    }

    /** What to ask a site: every name, and the first three words of the long ones (sites cut or reword titles). */
    fun queries(names: List<String>): List<String> = names.flatMap { n ->
        val words = n.trim().split(Regex("\\s+"))
        listOfNotNull(n, words.take(3).joinToString(" ").takeIf { words.size > 3 })
    }.distinctBy(::key).take(6)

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
