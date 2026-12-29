package io.github.n1th1n19.rtmon

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.roundToInt

/** One big CPU number over a graph that fills the bottom of the widget. */
class FocusDesign(private val kit: DrawKit) : Design {

    override fun draw(canvas: Canvas, width: Float, height: Float, history: Map<Stat, History>) {
        val stat = Stat.CPU
        val values = history[stat] ?: History()
        val number = Stats.measure(stat, values.latest).number
        val alert = Stats.needsAttention(stat, values.latest)
        val ink = if (alert) kit.warning else kit.ink
        val strip = height < 100f
        val left = if (strip) 16f else 18f
        val nameMiddle = if (strip) height * .3f else 24f

        canvas.save()
        // The graph reaches the edges, so it has to follow the widget's round corners.
        canvas.clipPath(Path().apply { addRoundRect(0f, 0f, width, height, kit.corner, kit.corner, Path.Direction.CW) })
        kit.graph(canvas, RectF(0f, height * .52f, width, height), stat, values, if (alert) kit.warning else kit.accent(stat), thickness = 2.5f, shade = 46)
        canvas.restore()

        val name = kit.text(canvas, kit.name(stat), left, nameMiddle, kit.labelSize * 1.1f, kit.medium, kit.ink)
        if (alert) kit.warning(canvas, left + name + 13f, nameMiddle)
        if (strip) {
            kit.text(canvas, number, width - left, nameMiddle, minOf(height * .38f, 30f), kit.led, ink, Paint.Align.RIGHT)
            return
        }
        val size = kit.fit("100%", (height * .38f).coerceAtMost(120f), kit.led, width - 2 * left)
        kit.text(canvas, number, left - size * .03f, nameMiddle + 14f + size * .38f, size, kit.led, ink)
        val peak = values.points.filterNotNull().maxOrNull()
        val told = if (peak == null) "" else kit.peak(peak.roundToInt())
        val taken = name + if (alert) 26f else 0f
        if (width >= 250f && taken + 10f + kit.width(told, kit.labelSize, kit.medium) <= width - 2 * left) {
            kit.text(canvas, told, width - left, nameMiddle, kit.labelSize, kit.medium, kit.quiet, Paint.Align.RIGHT)
        }
    }
}
