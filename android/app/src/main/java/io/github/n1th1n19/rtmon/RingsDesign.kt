package io.github.n1th1n19.rtmon

import android.graphics.Canvas
import android.graphics.Paint

/** Circular gauges with the number inside. */
class RingsDesign(private val kit: DrawKit) : Design {

    override fun draw(canvas: Canvas, width: Float, height: Float, history: Map<Stat, History>) {
        val padding = if (height < 100f) 6f else 12f
        val count = if (height < 100f && width < 250f) 2 else 4
        val columns = if (width >= height * 1.4f) count else 2
        val rows = count / columns
        val cellWidth = (width - 2 * padding) / columns
        val cellHeight = (height - 2 * padding) / rows
        val caption = if (rows == 1 && height >= 100f) kit.labelSize * 2.9f else 0f
        val radius = minOf(cellWidth, cellHeight - caption) / 2 - 3f

        Stat.values().take(count).forEachIndexed { i, stat ->
            val x = padding + (i % columns + .5f) * cellWidth
            val y = padding + (i / columns + .5f) * cellHeight - caption / 2
            drawRing(canvas, x, y, radius, stat, history[stat] ?: History(), caption > 0f)
        }
    }

    /** All four in one line, for a strip with round ends. */
    fun drawRow(canvas: Canvas, width: Float, height: Float, history: Map<Stat, History>) {
        val cell = (width - 16f) / 4
        val radius = minOf(cell / 2 - 5f, height / 2 - 6f)
        Stat.values().forEachIndexed { i, stat ->
            drawRing(canvas, 8f + (i + .5f) * cell, height / 2, radius, stat, history[stat] ?: History(), captioned = false)
        }
    }

    private fun drawRing(canvas: Canvas, x: Float, y: Float, radius: Float, stat: Stat, history: History, captioned: Boolean) {
        val measure = Stats.measure(stat, history.latest)
        val alert = Stats.needsAttention(stat, history.latest)
        val thickness = (radius * .19f).coerceIn(5f, 12f)
        val middle = radius - thickness / 2
        kit.arc(canvas, x, y, middle, 0f, 360f, thickness, kit.track)
        kit.arc(canvas, x, y, middle, -90f, 360f * history.level(stat), thickness, if (alert) kit.warning else kit.accent(stat))

        // The unit is in the caption, or left out where it is only a percent sign.
        val number = measure.number.removeSuffix("%")
        val room = (radius - thickness) * 1.55f
        val inside = alert && !captioned
        val size = kit.fit("100", radius * if (inside) .52f else .62f, kit.bold, room)
        val ink = if (alert) kit.warning else kit.ink
        val labelMax = maxOf(kit.labelSize, radius * .22f)
        val numberY = when {
            captioned -> y
            inside -> y + 1f // Leaves room for the triangle above.
            else -> y - labelMax * .42f
        }
        kit.text(canvas, number, x, numberY, size, kit.bold, ink, Paint.Align.CENTER)
        if (alert) kit.warning(canvas, x, numberY - size * .5f - 6f, size = 5f)
        if (captioned) {
            val first = y + radius + kit.labelSize
            kit.text(canvas, kit.name(stat), x, first, kit.labelSize * 1.15f, kit.medium, kit.ink, Paint.Align.CENTER)
            kit.text(canvas, kit.unit(measure), x, first + kit.labelSize * 1.35f, kit.labelSize, kit.medium, kit.quiet, Paint.Align.CENTER)
        } else {
            val label = if (radius >= 45f && measure.unit.isNotEmpty()) measure.unit else kit.name(stat)
            val labelSize = kit.fit(label, labelMax, kit.medium, room * .75f)
            kit.text(canvas, label, x, numberY + size * .42f + labelSize * .75f, labelSize, kit.medium, kit.quiet, Paint.Align.CENTER)
        }
    }
}
