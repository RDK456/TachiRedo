package app.tachiredo.extras

/** Minutes one chapter takes, from the time spent on the ones already read; six when there is nothing to go by. */
fun chapterMinutes(durations: List<Long>): Int {
    val real = durations.filter { it >= 20_000 }.sorted()
    if (real.isEmpty()) return 6
    return (real[real.size / 2] / 60_000).toInt().coerceAtLeast(1)
}

data class Read(val title: String, val year: Int, val millis: Long)

data class Wrapped(val chapters: Int, val minutes: Long, val top: List<Pair<String, Int>>)

fun wrapped(rows: List<Read>, year: Int): Wrapped {
    val mine = rows.filter { it.year == year }
    val top = mine.groupingBy { it.title }.eachCount().entries.sortedByDescending { it.value }.take(5).map { it.key to it.value }
    return Wrapped(mine.size, mine.sumOf { it.millis.coerceAtLeast(0) } / 60_000, top)
}

fun hashPin(pin: String, salt: String = java.util.UUID.randomUUID().toString()): String {
    val digest = java.security.MessageDigest.getInstance("SHA-256").digest((salt + pin).toByteArray())
    return salt + ":" + digest.joinToString("") { "%02x".format(it) }
}

fun pinMatches(pin: String, stored: String): Boolean =
    stored.contains(':') && hashPin(pin, stored.substringBefore(':')) == stored
