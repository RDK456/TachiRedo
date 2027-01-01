package app.tachiredo.desktop

import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.Shape
import java.awt.geom.Area
import java.awt.geom.Ellipse2D
import java.awt.geom.Path2D
import java.awt.geom.Rectangle2D
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Random
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Bubbles the way comics really draw them: gaps in the outline, white panels, tints, scans, joined bubbles. */
class BubbleArtTest {
    private class Drawn(val name: String, val image: BufferedImage, val bubbles: List<Rectangle>, val empty: Pair<Int, Int>? = null)

    private fun page(height: Int = 1700, paper: Color = Color.WHITE, draw: Graphics2D.() -> Unit): BufferedImage {
        val image = BufferedImage(1200, height, BufferedImage.TYPE_INT_RGB)
        image.createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            color = paper
            fillRect(0, 0, 1200, height)
            color = Color.BLACK
            stroke = BasicStroke(6f)
            for (top in 40..(height - 560) step 560) {
                drawRect(40, top, 1120, 520)
                // A figure and some hatching on the panel's white
                drawOval(820, top + 120, 180, 200)
                drawRoundRect(780, top + 320, 260, 196, 80, 80)
                fillArc(800, top + 90, 220, 180, 0, 180)
                val at = Random(top.toLong())
                stroke = BasicStroke(3f)
                repeat(50) { val x = 1060 + at.nextInt(70); val y = top + 20 + at.nextInt(440); drawLine(x, y, x + 20, y + 40) }
                stroke = BasicStroke(6f)
            }
            draw()
            dispose()
        }
        return image
    }

    private fun Graphics2D.words(x: Int, y: Int, ink: Color = Color.BLACK, size: Int = 30, vararg lines: String = arrayOf("DID YOU SEE", "THE NEW", "CHAPTER?")) {
        color = ink
        font = Font(Font.SANS_SERIF, Font.BOLD, size)
        lines.forEachIndexed { i, line ->
            drawString(line, x - fontMetrics.stringWidth(line) / 2, y + (i * 2 - lines.size + 1) * size * 6 / 10 + size / 3)
        }
    }

    private fun Graphics2D.bubble(shape: Shape, fill: Color = Color.WHITE, line: Color = Color.BLACK, thick: Float = 4f): Rectangle {
        color = fill
        fill(shape)
        color = line
        stroke = BasicStroke(thick)
        draw(shape)
        return shape.bounds
    }

    private fun oval(x: Int, y: Int, w: Int = 360, h: Int = 220) = Ellipse2D.Double(x.toDouble(), y.toDouble(), w.toDouble(), h.toDouble())

    private fun star(cx: Int, cy: Int): Shape = Path2D.Double().apply {
        for (i in 0 until 32) {
            val k = if (i % 2 == 0) 1.0 else 0.78
            val x = cx + 220 * k * cos(i * Math.PI / 16)
            val y = cy + 150 * k * sin(i * Math.PI / 16)
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        closePath()
    }

    private fun scanned(image: BufferedImage, quality: Float): BufferedImage {
        val at = Random(7)
        for (y in 0 until image.height) for (x in 0 until image.width) {
            val n = (at.nextGaussian() * 7).toInt()
            val c = Color(image.getRGB(x, y))
            fun dim(v: Int) = (30 + v * 178 / 255 + n).coerceIn(0, 255)
            image.setRGB(x, y, Color(dim(c.red), dim(c.green), dim(c.blue)).rgb)
        }
        val out = ByteArrayOutputStream()
        val writer = ImageIO.getImageWritersByFormatName("jpg").next()
        ImageIO.createImageOutputStream(out).use { stream ->
            writer.output = stream
            val how = writer.defaultWriteParam.apply { compressionMode = ImageWriteParam.MODE_EXPLICIT; compressionQuality = quality }
            writer.write(null, IIOImage(image, null, null), how)
        }
        return ImageIO.read(ByteArrayInputStream(out.toByteArray()))
    }

    private fun single(name: String, height: Int = 1700, draw: Graphics2D.() -> Rectangle): Drawn {
        lateinit var box: Rectangle
        return Drawn(name, page(height) { box = draw() }, listOf(box))
    }

    private val cases by lazy {
        buildList {
            add(single("plain") { bubble(oval(200, 130)).also { words(380, 240) } })
            add(single("thin outline") { bubble(oval(200, 130), thick = 1f).also { words(380, 240) } })
            add(single("gap in the outline") {
                bubble(oval(200, 130)).also { color = Color.WHITE; fillRect(372, 120, 9, 20); fillRect(550, 236, 20, 7); words(380, 240) }
            })
            add(single("over the panel border") { bubble(oval(200, 20)).also { words(380, 130) } })
            add(single("outline broken at the gutter") { bubble(oval(200, 20)).also { color = Color.WHITE; fillRect(376, 10, 8, 20); words(380, 130) } })
            add(single("yellow") { bubble(oval(200, 130), Color(255, 236, 150)).also { words(380, 240) } })
            add(single("grey") { bubble(oval(200, 130), Color(185, 185, 190)).also { words(380, 240) } })
            add(single("blue, no outline") { bubble(oval(200, 130), Color(150, 190, 235), Color(150, 190, 235)).also { words(380, 240) } })
            add(single("dark") { bubble(oval(200, 130), Color(25, 20, 30)).also { words(380, 240, Color.WHITE) } })
            add(single("shout") { bubble(star(400, 250)).also { words(400, 250) } })
            add(single("caption box") { bubble(Rectangle2D.Double(90.0, 90.0, 420.0, 150.0)).also { words(300, 165) } })
            add(single("crowded with text") { bubble(oval(200, 130)).also { words(380, 240, size = 44) } })
            add(single("little text") { bubble(oval(200, 130)).also { words(380, 240, lines = arrayOf("HUH?")) } })
            add(single("dots behind") {
                color = Color(90, 90, 90)
                for (y in 50 until 550 step 10) for (x in 50 until 760 step 10) fillOval(x, y, 5, 5)
                bubble(oval(200, 130)).also { words(380, 240) }
            })
            add(single("strip", 9000) { bubble(oval(300, 4700, 600, 380)).also { words(600, 4890, size = 48) } })
            val a = oval(120, 90, 340, 210)
            val b = oval(380, 250, 340, 210)
            add(
                Drawn("joined", page {
                    bubble(Area(a).apply { add(Area(b)) })
                    words(280, 190)
                    words(560, 360)
                }, listOf(a.bounds, b.bounds)),
            )
            listOf("plain", "gap in the outline", "joined", "dark", "yellow").forEach { name ->
                val from = first { it.name == name }
                val copy = BufferedImage(from.image.width, from.image.height, BufferedImage.TYPE_INT_RGB).apply { createGraphics().drawImage(from.image, 0, 0, null) }
                add(Drawn("$name, dim scan", scanned(copy, 0.45f), from.bubbles))
            }
            add(single("no bubble, only text") { words(380, 240); Rectangle(270, 170, 220, 140) })
        }
    }

    /** True if a tap pops about this bubble: not a scrap of it, not the whole panel. */
    private fun hit(page: Drawn, box: Rectangle, x: Int, y: Int): Boolean {
        val cut = bubbleAt(page.image, x.toFloat(), y.toFloat()) ?: return false
        // Two joined bubbles may pop as one
        val whole = page.bubbles.reduce { p, q -> p.union(q) }
        fun near(r: Rectangle) = cut.width in r.width * 7 / 10..r.width * 14 / 10 && cut.height in r.height * 7 / 10..r.height * 14 / 10
        return near(box) || near(whole)
    }

    @Test
    fun everyKindOfBubblePopsWhereverItIsTapped() {
        val missed = cases.flatMap { page ->
            page.bubbles.flatMapIndexed { n, box ->
                listOf("middle" to (0 to 0), "left" to (-box.width * 3 / 10 to 0), "right" to (box.width * 3 / 10 to 0), "low" to (0 to box.height * 3 / 10)).mapNotNull { (where, by) ->
                    "${page.name} #$n $where".takeUnless { hit(page, box, box.centerX.toInt() + by.first, box.centerY.toInt() + by.second) }
                }
            }
        }
        assertEquals(emptyList(), missed, "missed ${missed.size}:\n" + missed.joinToString("\n"))
    }

    @Test
    fun artIsLeftAlone() {
        val page = cases.first { it.name == "plain" }.image
        // The figure's face, its body, the empty part of a panel without text, the gutter
        listOf(910 to 260, 910 to 430, 300 to 900, 20 to 800).forEach { (x, y) -> assertNull(bubbleAt(page, x.toFloat(), y.toFloat()), "$x,$y") }
    }
}
