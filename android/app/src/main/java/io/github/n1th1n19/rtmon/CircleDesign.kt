package io.github.n1th1n19.rtmon

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Round widgets that show one stat. Everything scales with the diameter. */
class CircleDesign(private val kit: DrawKit) {

    private val race = RaceDesign(kit)
    private val cluster = ClusterDesign(kit)

    fun draw(canvas: Canvas, size: Float, look: CircleLook, history: History) {
        val stat = look.stat
        val c = size / 2
        val big = size > BIG
        kit.surface = kit.color(R.color.widget_background)
        when (look.style) {
            CircleStyle.REV_COUNTER ->
                return if (big) race.drawDial(canvas, c, c, c - 1.5f, stat, history)
                else race.drawSmallDial(canvas, c, c, c - 1f, stat, history, named = true)
            CircleStyle.DIGITAL_DIAL ->
                return if (big) cluster.drawDial(canvas, c, c, c - 1f, stat, history)
                else cluster.drawSmallDial(canvas, c, c, c - 1f, stat, history)
            else -> Unit
        }

        val alert = Stats.needsAttention(stat, history.latest)
        val color = if (alert) kit.warning else kit.accent(stat)
        val level = history.level(stat)
        canvas.save()
        canvas.clipPath(Path().apply { addCircle(c, c, c, Path.Direction.CW) })
        canvas.drawColor(kit.surface)
        when (look.style) {
            CircleStyle.RING -> {
                kit.arc(canvas, c, c, size * .41f, 0f, 360f, size * .08f, kit.track)
                kit.arc(canvas, c, c, size * .41f, -90f, 360f * level, size * .08f, color)
                drawReading(canvas, size, stat, history)
            }
            CircleStyle.DOT_RING -> {
                val ink = if (alert) kit.warning else kit.ink
                drawDots(canvas, size, if (big) 36 else 24, level, ink)
                drawReading(canvas, size, stat, history, face = kit.led, middle = .45f, label = .68f)
            }
            CircleStyle.GAUGE -> {
                kit.arc(canvas, c, c, size * .4f, 135f, 270f, size * .08f, kit.track)
                kit.arc(canvas, c, c, size * .4f, 135f, 270f * level, size * .08f, color)
                drawReading(canvas, size, stat, history, middle = .48f, label = .85f)
            }
            CircleStyle.SEGMENTS -> {
                val lit = (SEGMENTS * level).roundToInt()
                for (i in 0 until SEGMENTS) {
                    kit.arc(canvas, c, c, size * .4f, -87f + i * 30f, 24f, size * .1f, if (i < lit) color else kit.track, Paint.Cap.BUTT)
                }
                drawReading(canvas, size, stat, history)
            }
            CircleStyle.LIQUID -> {
                if (history.latest != null) drawLiquid(canvas, size, level, color)
                // Red on red would be hard to read, so only the triangle and the liquid change.
                drawReading(canvas, size, stat, history, ink = kit.ink, quiet = kit.ink)
            }
            CircleStyle.PIE -> drawPie(canvas, size, stat, history, color)
            CircleStyle.PULSE -> {
                kit.graph(canvas, RectF(0f, size * .55f, size, size * .97f), stat, history, color, maxOf(2f, size * .015f), shade = 51)
                drawReading(canvas, size, stat, history, middle = .31f, label = .5f)
            }
            CircleStyle.ICON -> drawIcon(canvas, size, stat, history, big)
            else -> Unit
        }
        canvas.restore()
    }

    /** The number with its name underneath. [middle] and [label] are heights, as parts of the size. */
    private fun drawReading(
        canvas: Canvas, size: Float, stat: Stat, history: History, face: Typeface = kit.bold,
        middle: Float = .46f, label: Float = .645f, ink: Int = kit.ink, quiet: Int = kit.quiet
    ) {
        val c = size / 2
        val measure = Stats.measure(stat, history.latest)
        val alert = Stats.needsAttention(stat, history.latest)
        // Small circles only have room for the digits.
        val number = if (size > BIG) measure.number else measure.number.removeSuffix("%")
        val wanted = size * if (face == kit.led) .33f else .27f
        val textSize = kit.fit(number, wanted, face, size * .62f)
        val color = if (alert && ink == quiet) ink else if (alert) kit.warning else ink
        kit.text(canvas, number, c, size * middle, textSize, face, color, Paint.Align.CENTER)
        kit.text(canvas, measure.unit.ifEmpty { kit.name(stat) }, c, size * label, labelSize(size), kit.medium, quiet, Paint.Align.CENTER)
        if (alert) kit.warning(canvas, c, size * (middle - .195f), size = size * .055f)
    }

    private fun labelSize(size: Float) = if (size < 74f) size * .162f else maxOf(12f, size * .105f)

    private fun drawDots(canvas: Canvas, size: Float, count: Int, level: Float, ink: Int) {
        val lit = (count * level).roundToInt()
        kit.stroke.strokeCap = Paint.Cap.ROUND
        kit.stroke.strokeWidth = size * .05f
        for (i in 0 until count) {
            val angle = Math.toRadians(-90.0 + i * 360.0 / count)
            kit.stroke.color = if (i < lit) ink else kit.color(R.color.widget_dot_off)
            canvas.drawPoint(
                size / 2 + cos(angle).toFloat() * size * .415f, size / 2 + sin(angle).toFloat() * size * .415f, kit.stroke
            )
        }
    }

    private fun drawLiquid(canvas: Canvas, size: Float, level: Float, color: Int) {
        val y = size * (1 - level)
        val wave = Path().apply {
            moveTo(0f, y)
            quadTo(size * .25f, y - size * .06f, size * .5f, y)
            quadTo(size * .75f, y + size * .06f, size, y)
        }
        kit.fill.color = color
        kit.fill.alpha = 97
        canvas.drawPath(Path(wave).apply { lineTo(size, size); lineTo(0f, size); close() }, kit.fill)
        kit.stroke.color = color
        kit.stroke.strokeWidth = maxOf(2f, size * .015f)
        canvas.drawPath(wave, kit.stroke)
    }

    private fun drawPie(canvas: Canvas, size: Float, stat: Stat, history: History, color: Int) {
        val c = size / 2
        val radius = size * .24f
        val y = size * .35f
        kit.fill.color = kit.track
        canvas.drawCircle(c, y, radius, kit.fill)
        kit.fill.color = color
        canvas.drawArc(RectF(c - radius, y - radius, c + radius, y + radius), -90f, 360f * history.level(stat), true, kit.fill)

        val measure = Stats.measure(stat, history.latest)
        val alert = Stats.needsAttention(stat, history.latest)
        val reading = "${measure.number} ${measure.unit}".trim()
        val name = kit.name(stat)
        val label = labelSize(size)
        kit.text(canvas, name, c, size * .67f, label, kit.medium, kit.quiet, Paint.Align.CENTER)
        val textSize = kit.fit(reading, label * 1.2f, kit.bold, size * .58f)
        kit.text(canvas, reading, c, size * .82f, textSize, kit.bold, if (alert) kit.warning else kit.ink, Paint.Align.CENTER)
        if (alert) kit.warning(canvas, c - kit.width(name, label, kit.medium) / 2 - size * .1f, size * .67f, size = size * .055f)
    }

    private fun drawIcon(canvas: Canvas, size: Float, stat: Stat, history: History, big: Boolean) {
        val c = size / 2
        val alert = Stats.needsAttention(stat, history.latest)
        val ink = if (alert) kit.warning else kit.ink
        kit.arc(canvas, c, c, size * .455f, 0f, 360f, size * .03f, kit.track)
        kit.arc(canvas, c, c, size * .455f, -90f, 360f * history.level(stat), size * .03f, ink)
        val step = size * (if (big) .36f else .4f) / 9
        val rows = ICONS.getValue(stat)
        kit.stroke.color = ink
        kit.stroke.strokeCap = Paint.Cap.ROUND
        kit.stroke.strokeWidth = step * .82f
        rows.forEachIndexed { row, dots ->
            dots.forEachIndexed { column, dot ->
                if (dot == '#') canvas.drawPoint(c + (column - 4) * step, size * .36f + (row - 4) * step, kit.stroke)
            }
        }
        val measure = Stats.measure(stat, history.latest)
        val textSize = kit.fit(measure.number, size * if (big) .18f else .22f, kit.led, size * .56f)
        kit.text(canvas, measure.number, c, size * .72f, textSize, kit.led, ink, Paint.Align.CENTER)
        if (alert) kit.warning(canvas, c, size * .855f, size = size * .05f)
        else if (big) kit.text(canvas, measure.unit, c, size * .84f, size * .08f, kit.medium, kit.quiet, Paint.Align.CENTER)
    }

    private companion object {
        /** Above this diameter in dp there is room for more detail. */
        const val BIG = 100f
        const val SEGMENTS = 12

        val ICONS = mapOf(
            Stat.CPU to listOf(
                "..#.#.#..", ".#######.", "##.....##", ".#.###.#.", "##.###.##", ".#.###.#.", "##.....##", ".#######.", "..#.#.#.."
            ),
            Stat.RAM to listOf(
                ".........", "#########", "#.......#", "#.#.#.#.#", "#.#.#.#.#", "#.......#", "#########", ".#.#.#.#.", "........."
            ),
            Stat.BATTERY to listOf(
                "...###...", "..#####..", "..#...#..", "..#...#..", "..#####..", "..#####..", "..#####..", "..#####..", "..#####.."
            ),
            Stat.NETWORK to listOf(
                "...#.....", "..###....", ".#####...", "...#..#..", "...#..#..", "...#..#..", "....#####", ".....###.", "......#.."
            ),
        )
    }
}
