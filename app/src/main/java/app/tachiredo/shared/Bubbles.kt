package app.tachiredo.shared

import kotlin.math.abs

/**
 * Speech bubbles on a shrunk page: a patch of one tone with lettering in it, whatever the tone, and lettering
 * that stands on bare paper. Compiled into both the phone and the PC app.
 */
class Bubbles(val width: Int, val height: Int, private val tone: ByteArray, private val rtl: Boolean) {
    data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width get() = right - left
        val height get() = bottom - top
    }

    /** [mask] covers [box], row by row: true where the bubble, its lettering and its outline are. */
    class Shape(val box: Box, val mask: BooleanArray, internal val score: Double = 0.0) {
        /** Whether the point is in the bubble, or no further than [slack] from it. */
        internal fun holds(x: Int, y: Int, slack: Int): Boolean {
            for (py in maxOf(y - slack, box.top)..minOf(y + slack, box.bottom - 1)) {
                for (px in maxOf(x - slack, box.left)..minOf(x + slack, box.right - 1)) {
                    if (mask[(py - box.top) * box.width + (px - box.left)]) return true
                }
            }
            return false
        }
    }

    private fun tone(i: Int) = tone[i].toInt() and 255

    /** Scans are rarely white, so what counts as light follows the page's own paper. */
    private val paper: Int by lazy {
        val counts = IntArray(256)
        for (b in tone) counts[b.toInt() and 255]++
        var left = tone.size / 20
        var level = 255
        while (level > 0 && left >= counts[level]) left -= counts[level--]
        level
    }

    /** The white and black bubbles in reading order: top to bottom, and in one row by the direction of reading. */
    val all: List<Shape> by lazy {
        val light = (paper - 45).coerceIn(120, 205)
        val found = best(shapes { tone(it) >= light } + shapes { tone(it) <= 90 })
        val rows = mutableListOf<MutableList<Shape>>()
        found.sortedBy { it.box.top }.forEach { s ->
            val row = rows.lastOrNull()?.takeIf { s.box.top < it.first().box.top + it.first().box.height / 2 }
            if (row != null) row += s else rows += mutableListOf(s)
        }
        rows.flatMap { row -> row.sortedBy { if (rtl) -it.box.left else it.box.left } }
    }

    /** The bubble at, or right next to, a point. Slow on a long strip: not for the main thread. */
    fun find(x: Int, y: Int): Shape? {
        if (x !in 0 until width || y !in 0 until height) return null
        all.firstOrNull { it.holds(x, y, 0) }?.let { return it }
        all.firstOrNull { it.holds(x, y, TAP) }?.let { return it }
        // A grey or coloured one: whatever has the tone that is commonest around the tap
        val counts = IntArray(16)
        around(x, y, 14) { counts[tone(it) / 16]++ }
        val common = counts.indices.maxBy { counts[it] } * 16 + 8
        return best(shapes { abs(tone(it) - common) <= 24 }).firstOrNull { it.holds(x, y, TAP) } ?: lettering(x, y)
    }

    private inline fun around(x: Int, y: Int, reach: Int, each: (Int) -> Unit) {
        for (py in maxOf(y - reach, 0)..minOf(y + reach, height - 1)) {
            for (px in maxOf(x - reach, 0)..minOf(x + reach, width - 1)) each(py * width + px)
        }
    }

    /** The best of the shapes that cover the same spot. */
    private fun best(shapes: List<Shape>): List<Shape> {
        val kept = mutableListOf<Shape>()
        shapes.sortedByDescending { it.score }.forEach { s -> if (kept.none { overlaps(it.box, s.box) }) kept += s }
        return kept
    }

    /** Neighbours may cross at a corner. */
    private fun overlaps(a: Box, b: Box): Boolean {
        val w = minOf(a.right, b.right) - maxOf(a.left, b.left)
        val h = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)
        return w > 0 && h > 0 && w * h * 4L > minOf(a.width * a.height, b.width * b.height)
    }

    /**
     * Every patch of ink that looks like a bubble. Outlines have gaps and bubbles touch, so the patches are also
     * looked for with everything narrower than 2, 4 and 8 pixels closed.
     */
    private fun shapes(ink: (Int) -> Boolean): List<Shape> {
        // How far each pixel of ink is from the nearest that is not, up to a little more than is ever asked
        val depth = ByteArray(width * height)
        for (i in depth.indices) {
            if (!ink(i)) continue
            val x = i % width
            var d = 9
            if (x > 0) d = minOf(d, depth[i - 1] + 1)
            if (i >= width) {
                d = minOf(d, depth[i - width] + 1)
                if (x > 0) d = minOf(d, depth[i - width - 1] + 1)
                if (x < width - 1) d = minOf(d, depth[i - width + 1] + 1)
            }
            depth[i] = d.toByte()
        }
        for (i in depth.indices.reversed()) {
            var d = depth[i].toInt()
            if (d == 0) continue
            val x = i % width
            if (x < width - 1) d = minOf(d, depth[i + 1] + 1)
            if (i + width < depth.size) {
                d = minOf(d, depth[i + width] + 1)
                if (x > 0) d = minOf(d, depth[i + width - 1] + 1)
                if (x < width - 1) d = minOf(d, depth[i + width + 1] + 1)
            }
            depth[i] = d.toByte()
        }
        val found = mutableListOf<Shape>()
        var queue = IntArray(1024)
        for (closed in intArrayOf(0, 1, 2, 4)) {
            val seen = BooleanArray(depth.size)
            for (start in depth.indices) {
                if (seen[start] || depth[start] <= closed) continue
                var head = 0
                var tail = 0
                var l = width
                var t = height
                var r = 0
                var b = 0
                fun add(i: Int) {
                    if (seen[i] || depth[i] <= closed) return
                    seen[i] = true
                    if (tail == queue.size) queue = queue.copyOf(tail * 2)
                    queue[tail++] = i
                }
                add(start)
                while (head < tail) {
                    val i = queue[head++]
                    val px = i % width
                    val py = i / width
                    l = minOf(l, px)
                    r = maxOf(r, px)
                    t = minOf(t, py)
                    b = maxOf(b, py)
                    if (px < width - 1) add(i + 1)
                    if (px > 0) add(i - 1)
                    if (py < height - 1) add(i + width)
                    if (py > 0) add(i - width)
                }
                // Too small to hold words
                if (tail < 60 || r - l < 12 || b - t < 8) continue
                // The paper or the gutter between panels runs from one side of the page to the other; a bubble does not
                if ((l <= closed && r >= width - 1 - closed) || (t <= closed && b >= height - 1 - closed)) continue
                if ((r - l + 1).toLong() * (b - t + 1) > width.toLong() * minOf(height, width * 3 / 2) / 3) continue
                shape(l, t, r, b, closed, queue, tail, depth)?.let { found += it }
            }
        }
        return found
    }

    /** The patch in [queue], grown back by what was [closed], if it looks like a bubble. */
    private fun shape(l: Int, t: Int, r: Int, b: Int, closed: Int, queue: IntArray, count: Int, depth: ByteArray): Shape? {
        val reach = closed + EDGE
        val box = Box((l - reach).coerceAtLeast(0), (t - reach).coerceAtLeast(0), (r + 1 + reach).coerceAtMost(width), (b + 1 + reach).coerceAtMost(height))
        val w = box.width
        val h = box.height
        fun ink(i: Int) = depth[(i / w + box.top) * width + i % w + box.left] > 0
        val patch = BooleanArray(w * h)
        for (n in 0 until count) patch[(queue[n] / width - box.top) * w + (queue[n] % width - box.left)] = true
        repeat(closed) { widen(patch, w, h, ::ink) }

        // What cannot be reached from the edge of the box without crossing the patch is inside it: the lettering
        val outside = BooleanArray(w * h)
        val open = IntArray(w * h)
        var size = 0
        fun flood(into: BooleanArray, from: Int, free: (Int) -> Boolean): Int {
            size = 0
            fun go(i: Int) {
                if (into[i] || !free(i)) return
                into[i] = true
                open[size++] = i
            }
            go(from)
            var at = 0
            while (at < size) {
                val i = open[at++]
                if (i % w < w - 1) go(i + 1)
                if (i % w > 0) go(i - 1)
                if (i + w < w * h) go(i + w)
                if (i >= w) go(i - w)
            }
            return size
        }
        for (i in 0 until w * h) {
            if (i < w || i >= w * (h - 1) || i % w == 0 || i % w == w - 1) flood(outside, i) { !patch[it] }
        }
        val inside = outside.count { !it }
        if (inside < 250) return null
        val letters = (0 until w * h).count { !outside[it] && !ink(it) }
        // Bubbles carry text; blank patches and busy art do not
        if (letters < inside / 100 || letters > inside * 3 / 5) return null

        // A panel holds a figure, one big thing; a bubble holds many small ones
        val seen = outside.copyOf()
        for (n in 0 until count) flood(seen, (queue[n] / width - box.top) * w + (queue[n] % width - box.left), ::ink)
        for (i in seen.indices) {
            if (seen[i]) continue
            val thing = flood(seen, i) { true }
            val rows = (0 until thing).maxOf { open[it] / w } - i / w
            val columns = (0 until thing).maxOf { open[it] % w } - (0 until thing).minOf { open[it] % w }
            if (thing > inside / 4 || (rows > width / 10 && columns > width / 10)) return null
        }

        // A shout may be jagged, but something large with a bite out of it is a panel with a figure at its border
        val solid = inside / hull(outside, w, h)
        val large = inside / (width.toDouble() * width)
        if (solid < minOf(0.6 + large, 0.9)) return null
        val score = solid - 0.01 * closed - 0.4 * large
        val mask = BooleanArray(w * h) { !outside[it] }
        repeat(EDGE) { widen(mask, w, h) { true } }
        // Trimmed to what the bubble takes, so the same one found in two ways has one box
        return trimmed(box, mask, score)
    }

    private fun trimmed(box: Box, mask: BooleanArray, score: Double): Shape {
        val w = box.width
        val on = mask.indices.filter { mask[it] }
        val left = on.minOf { it % w }
        val right = on.maxOf { it % w } + 1
        val top = on.first() / w
        val bottom = on.last() / w + 1
        val kept = Box(box.left + left, box.top + top, box.left + right, box.top + bottom)
        return Shape(kept, BooleanArray(kept.width * kept.height) { mask[(it / kept.width + top) * w + it % kept.width + left] }, score)
    }

    /** One pixel more on every side, where [free]. */
    private inline fun widen(mask: BooleanArray, w: Int, h: Int, free: (Int) -> Boolean) {
        val last = mask.copyOf()
        for (i in mask.indices) {
            if (last[i] || !free(i)) continue
            val x = i % w
            mask[i] = (x > 0 && last[i - 1]) || (x < w - 1 && last[i + 1]) || (i >= w && last[i - w]) || (i + w < w * h && last[i + w])
        }
    }

    /** The area of the tightest shape without dents around what is not [outside]. */
    private fun hull(outside: BooleanArray, w: Int, h: Int): Double {
        val left = mutableListOf<IntArray>()
        val right = mutableListOf<IntArray>()
        fun turn(a: IntArray, b: IntArray, c: IntArray) = (b[0] - a[0]).toLong() * (c[1] - a[1]) - (b[1] - a[1]).toLong() * (c[0] - a[0])
        fun push(line: MutableList<IntArray>, p: IntArray, way: Int) {
            while (line.size > 1 && turn(line[line.size - 2], line.last(), p) * way >= 0) line.removeAt(line.size - 1)
            line += p
        }
        for (y in 0 until h) {
            val first = (0 until w).firstOrNull { !outside[y * w + it] } ?: continue
            val last = (w - 1 downTo 0).first { !outside[y * w + it] } + 1
            for (py in intArrayOf(y, y + 1)) {
                push(left, intArrayOf(first, py), 1)
                push(right, intArrayOf(last, py), -1)
            }
        }
        val around = left + right.reversed()
        var twice = 0L
        for (i in around.indices) {
            val p = around[i]
            val q = around[(i + 1) % around.size]
            twice += p[0].toLong() * q[1] - q[0].toLong() * p[1]
        }
        return maxOf(abs(twice) / 2.0, 1.0)
    }

    /** Words with no bubble around them: the letters near the point and those near them, on bare paper. */
    private fun lettering(x: Int, y: Int): Shape? {
        val light = (paper - 45).coerceIn(120, 205)
        fun dark(i: Int) = tone(i) < light
        val most = width / 8
        val seen = HashSet<Int>()
        var box: Box? = null
        var letters = 0
        val waiting = ArrayDeque(listOf(Box(x - 4, y - 4, x + 5, y + 5)))
        while (waiting.isNotEmpty()) {
            val near = waiting.removeFirst()
            for (py in maxOf(near.top - GAP, 0) until minOf(near.bottom + GAP, height)) {
                for (px in maxOf(near.left - GAP, 0) until minOf(near.right + GAP, width)) {
                    val start = py * width + px
                    if (start in seen || !dark(start)) continue
                    val letter = mark(start, seen, ::dark)
                    // Something larger than a letter: this is art
                    if (letter.width > most || letter.height > most) return null
                    if (letter.width < 2 && letter.height < 2) continue
                    letters++
                    waiting += letter
                    val b = box
                    box = if (b == null) letter else Box(minOf(b.left, letter.left), minOf(b.top, letter.top), maxOf(b.right, letter.right), maxOf(b.bottom, letter.bottom))
                    if (box.width > width * 2 / 3 || box.height > width * 2 / 3) return null
                }
            }
        }
        val words = box ?: return null
        if (letters < 3) return null
        val all = Box((words.left - 8).coerceAtLeast(0), (words.top - 8).coerceAtLeast(0), (words.right + 8).coerceAtMost(width), (words.bottom + 8).coerceAtMost(height))
        return Shape(all, BooleanArray(all.width * all.height) { true })
    }

    /** The box of the joined dark pixels from [start], given up on once it is clearly no letter. */
    private fun mark(start: Int, seen: HashSet<Int>, dark: (Int) -> Boolean): Box {
        val queue = ArrayDeque(listOf(start))
        seen += start
        var box = Box(start % width, start / width, start % width + 1, start / width + 1)
        while (queue.isNotEmpty() && box.width <= width / 8 && box.height <= width / 8) {
            val i = queue.removeFirst()
            val px = i % width
            val py = i / width
            box = Box(minOf(box.left, px), minOf(box.top, py), maxOf(box.right, px + 1), maxOf(box.bottom, py + 1))
            around(px, py, 1) { if (dark(it) && seen.add(it)) queue += it }
        }
        return box
    }

    companion object {
        /** How far the mask reaches past the patch, to take the drawn outline along. */
        private const val EDGE = 3

        /** How far off a tap may land. */
        private const val TAP = 10

        /** The widest space between two letters, or two lines, of the same words. */
        private const val GAP = 12

        /** The width bubbles are looked for at. */
        private const val WIDTH = 600

        /**
         * A page of any size, read row by row as RGB. Every pixel counts towards the smaller one: picking single
         * pixels would lose thin outlines, and the bubble would run out into the page.
         */
        fun of(width: Int, height: Int, rtl: Boolean, row: (y: Int, into: IntArray) -> Unit): Bubbles {
            val w = width.coerceAtMost(WIDTH)
            val h = (height.toLong() * w / width).toInt().coerceAtLeast(1)
            val tone = ByteArray(w * h)
            val line = IntArray(width)
            val sum = IntArray(w)
            val count = IntArray(w)
            var at = 0
            for (y in 0 until height) {
                val to = (y.toLong() * h / height).toInt()
                if (to != at) {
                    for (x in 0 until w) tone[at * w + x] = (sum[x] / count[x]).toByte()
                    sum.fill(0)
                    count.fill(0)
                    at = to
                }
                row(y, line)
                for (x in 0 until width) {
                    val c = line[x]
                    val s = (x.toLong() * w / width).toInt()
                    sum[s] += ((c shr 16 and 255) + (c shr 8 and 255) + (c and 255)) / 3
                    count[s]++
                }
            }
            for (x in 0 until w) tone[at * w + x] = (sum[x] / count[x]).toByte()
            return Bubbles(w, h, tone, rtl)
        }
    }
}
