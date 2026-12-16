package app.tachiredo.desktop

/** How many pages before the end the next chapter should start loading: about half a minute's reading, 5 to 15. */
internal class Pace {
    private var lastAt = 0L
    private var perPage = 0.0

    fun ahead(now: Long): Int {
        val gap = now - lastAt
        lastAt = now
        // A break, or two callbacks for one turn, says nothing about reading speed
        if (gap in 400..90_000) perPage = if (perPage == 0.0) gap.toDouble() else perPage * 0.7 + gap * 0.3
        if (perPage == 0.0) return 5
        return (30_000 / perPage).toInt().coerceIn(5, 15)
    }
}
