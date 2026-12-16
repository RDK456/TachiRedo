package app.tachiredo.desktop

import kotlin.math.PI
import kotlin.math.sin

/** Your own words for names and terms of one series, one "as translated = as you want it" per line. */
internal object Glossary {
    fun apply(text: String, glossary: String): String = glossary.lines().fold(text) { acc, line ->
        val from = line.substringBefore('=', "").trim()
        val to = line.substringAfter('=', "").trim()
        if (from.isEmpty() || to.isEmpty()) acc else acc.replace(Regex("(?i)(?<![\\p{L}])" + Regex.escape(from) + "(?![\\p{L}])"), Regex.escapeReplacement(to))
    }
}

/** A quiet, endless chord that suits how dark a page is. Made here, so there is nothing to download. */
internal object Mood {
    const val RATE = 22050

    enum class Scene(val notes: List<Int>) {
        DARK(listOf(55, 65, 82)),
        CALM(listOf(110, 138, 165)),
        BRIGHT(listOf(131, 165, 196)),
    }

    /** [brightness] is the page's average, 0 to 255. Manga paper is white, so the bands sit high. */
    fun of(brightness: Int): Scene = when {
        brightness < 120 -> Scene.DARK
        brightness < 205 -> Scene.CALM
        else -> Scene.BRIGHT
    }

    /** Eight seconds of 16-bit mono that loops without a click: every note completes whole cycles in that time. */
    fun samples(scene: Scene): ShortArray = ShortArray(RATE * 8) { i ->
        val t = i.toDouble() / RATE
        val swell = 0.75 + 0.25 * sin(2 * PI * t / 8)
        val sum = scene.notes.sumOf { sin(2 * PI * it * t) }
        (sum / scene.notes.size * swell * 2600).toInt().toShort()
    }
}
