package app.tachiredo.shared

/**
 * Speech bubbles on a shrunk page: a light patch with lettering in it, or a dark one with light lettering.
 * Compiled into both the phone and the PC app.
 */
object Bubbles {
    data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width get() = right - left
        val height get() = bottom - top
    }

    /** [mask] covers [box], row by row: true where the bubble, its lettering and its outline are. */
    class Shape(val box: Box, val mask: BooleanArray)

    /** How far the mask reaches past the patch, to take the drawn outline along. */
    private const val EDGE = 3

    /** The bubble at, or right next to, a point. */
    fun find(width: Int, height: Int, x: Int, y: Int, light: (x: Int, y: Int) -> Boolean): Shape? {
        if (x !in 0 until width || y !in 0 until height) return null
        return around(width, height, x, y, light) ?: around(width, height, x, y) { px, py -> !light(px, py) }
    }

    /** Every bubble on the page in reading order: top to bottom, and in one row by the direction of reading. */
    fun all(width: Int, height: Int, rtl: Boolean, light: (x: Int, y: Int) -> Boolean): List<Shape> {
        val found = mutableListOf<Shape>()
        for (ink in listOf(light, { x: Int, y: Int -> !light(x, y) })) {
            val seen = BooleanArray(width * height)
            for (i in seen.indices) {
                if (seen[i] || !ink(i % width, i / width)) continue
                val shape = shape(width, height, i, seen, ink) ?: continue
                // The inside of a bubble already taken is not a second one
                if (found.none { overlaps(it.box, shape.box) }) found += shape
            }
        }
        val rows = mutableListOf<MutableList<Shape>>()
        found.sortedBy { it.box.top }.forEach { s ->
            val row = rows.lastOrNull()?.takeIf { s.box.top < it.first().box.top + it.first().box.height / 2 }
            if (row != null) row += s else rows += mutableListOf(s)
        }
        return rows.flatMap { row -> row.sortedBy { if (rtl) -it.box.left else it.box.left } }
    }

    private fun overlaps(a: Box, b: Box) = a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom

    /** A tap often lands on the lettering, so the closest patch nearby that is a bubble will do. */
    private fun around(width: Int, height: Int, x: Int, y: Int, ink: (Int, Int) -> Boolean): Shape? {
        val seen = BooleanArray(width * height)
        for (d in 0..10) {
            for (dy in -d..d) {
                for (dx in -d..d) {
                    if (maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) != d) continue
                    val px = x + dx
                    val py = y + dy
                    if (px !in 0 until width || py !in 0 until height || seen[py * width + px] || !ink(px, py)) continue
                    shape(width, height, py * width + px, seen, ink)?.let { return it }
                }
            }
        }
        return null
    }

    /** The patch starting at [start], if it looks like a bubble. */
    private fun shape(width: Int, height: Int, start: Int, seen: BooleanArray, ink: (Int, Int) -> Boolean): Shape? {
        var queue = IntArray(256)
        var head = 0
        var tail = 0
        var l = width
        var t = height
        var r = 0
        var b = 0
        fun add(px: Int, py: Int) {
            if (px !in 0 until width || py !in 0 until height) return
            val i = py * width + px
            if (seen[i] || !ink(px, py)) return
            seen[i] = true
            if (tail == queue.size) queue = queue.copyOf(tail * 2)
            queue[tail++] = i
        }
        add(start % width, start / width)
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
        if (tail < 40) return null
        val area = (r - l + 1).toLong() * (b - t + 1)
        // The paper or the gutter between panels runs from one side of the page to the other; a bubble does not
        val spans = (l == 0 && r == width - 1) || (t == 0 && b == height - 1)
        if (spans || area > width.toLong() * height / 4) return null

        val box = Box((l - EDGE).coerceAtLeast(0), (t - EDGE).coerceAtLeast(0), (r + 1 + EDGE).coerceAtMost(width), (b + 1 + EDGE).coerceAtMost(height))
        val w = box.width
        val h = box.height
        val patch = BooleanArray(w * h)
        for (n in 0 until tail) patch[(queue[n] / width - box.top) * w + (queue[n] % width - box.left)] = true
        // What cannot be reached from the edge of the box without crossing the patch is inside it: the lettering
        val outside = BooleanArray(w * h)
        val open = IntArray(w * h)
        var from = 0
        var to = 0
        fun reach(px: Int, py: Int) {
            if (px !in 0 until w || py !in 0 until h) return
            val i = py * w + px
            if (outside[i] || patch[i]) return
            outside[i] = true
            open[to++] = i
        }
        for (px in 0 until w) {
            reach(px, 0)
            reach(px, h - 1)
        }
        for (py in 0 until h) {
            reach(0, py)
            reach(w - 1, py)
        }
        while (from < to) {
            val i = open[from++]
            reach(i % w + 1, i / w)
            reach(i % w - 1, i / w)
            reach(i % w, i / w + 1)
            reach(i % w, i / w - 1)
        }
        val inside = w * h - to
        val lettering = inside - tail
        // Bubbles carry text and are roundish or boxy; blank patches and ragged art are neither
        if (lettering < inside / 100 || lettering > inside * 3 / 5 || inside < (r - l + 1) * (b - t + 1) * 2 / 5) return null

        var mask = BooleanArray(w * h) { !outside[it] }
        repeat(EDGE) {
            val last = mask
            mask = BooleanArray(w * h) { i ->
                val px = i % w
                last[i] || (px > 0 && last[i - 1]) || (px < w - 1 && last[i + 1]) || (i >= w && last[i - w]) || (i + w < w * h && last[i + w])
            }
        }
        return Shape(box, mask)
    }
}
