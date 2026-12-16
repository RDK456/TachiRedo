package app.tachiredo.reader

/** A panel's place on the page, in pixels. */
data class Panel(val left: Int, val top: Int, val right: Int, val bottom: Int)

/** Finds the panels of a page by the empty gutters between them: rows first, then the columns inside each row. */
object Panels {
    fun find(width: Int, height: Int, rightToLeft: Boolean, blank: (x: Int, y: Int) -> Boolean): List<Panel> {
        val out = mutableListOf<Panel>()
        for (rows in runs(height) { y -> mostly(width) { x -> blank(x, y) } }) {
            val columns = runs(width) { x -> mostly(rows.last - rows.first + 1) { i -> blank(x, rows.first + i) } }
            for (cols in if (rightToLeft) columns.reversed() else columns) {
                out += Panel(cols.first, rows.first, cols.last + 1, rows.last + 1)
            }
        }
        return out.ifEmpty { listOf(Panel(0, 0, width, height)) }
    }

    private inline fun mostly(n: Int, empty: (Int) -> Boolean): Boolean {
        var marks = 0
        for (i in 0 until n) if (!empty(i) && ++marks > n / 50) return false
        return true
    }

    /** Stretches of at least a twelfth of [n] with something drawn in them. */
    private fun runs(n: Int, empty: (Int) -> Boolean): List<IntRange> {
        val out = mutableListOf<IntRange>()
        var start = -1
        for (i in 0..n) {
            val gap = i == n || empty(i)
            if (!gap && start < 0) start = i
            if (gap && start >= 0) {
                if (i - start >= n / 12) out += start until i
                start = -1
            }
        }
        return out
    }
}
