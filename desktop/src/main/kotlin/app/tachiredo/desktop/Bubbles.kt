package app.tachiredo.desktop

/** The speech bubble around a point: the light area connected to it, as a box. */
internal object Bubbles {
    data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int)

    fun find(width: Int, height: Int, x: Int, y: Int, light: (x: Int, y: Int) -> Boolean): Box? {
        if (x !in 0 until width || y !in 0 until height) return null
        val start = nearestLight(width, height, x, y, light) ?: return null
        val seen = BooleanArray(width * height)
        val queue = IntArray(width * height)
        var head = 0
        var tail = 0
        seen[start] = true
        queue[tail++] = start
        var l = width
        var t = height
        var r = 0
        var b = 0
        fun add(px: Int, py: Int) {
            if (px !in 0 until width || py !in 0 until height) return
            val i = py * width + px
            if (seen[i] || !light(px, py)) return
            seen[i] = true
            queue[tail++] = i
        }
        while (head < tail) {
            val i = queue[head++]
            val px = i % width
            val py = i / width
            l = minOf(l, px)
            r = maxOf(r, px)
            t = minOf(t, py)
            b = maxOf(b, py)
            add(px + 1, py)
            add(px - 1, py)
            add(px, py + 1)
            add(px, py - 1)
        }
        val area = (r - l + 1).toLong() * (b - t + 1)
        // A speck is a letter's inside; most of the page is the paper itself
        // The paper or the gutter between panels runs from one side of the page to the other; a bubble does not
        val spans = (l == 0 && r == width - 1) || (t == 0 && b == height - 1)
        if (tail < 40 || spans || area > width.toLong() * height / 4) return null
        return Box(l, t, r + 1, b + 1)
    }

    /** A tap often lands on the lettering, so a light pixel close by will do. */
    private fun nearestLight(width: Int, height: Int, x: Int, y: Int, light: (Int, Int) -> Boolean): Int? {
        for (d in 0..8) {
            for (dy in -d..d) {
                for (dx in -d..d) {
                    val px = x + dx
                    val py = y + dy
                    if (px in 0 until width && py in 0 until height && light(px, py)) return py * width + px
                }
            }
        }
        return null
    }
}
