package io.github.n1th1n19.rtmon

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF

/** One thick bar per stat. */
class BarsDesign(private val kit: DrawKit) : Design {

    override fun draw(canvas: Canvas, width: Float, height: Float, history: Map<Stat, History>) {
        val beside = width >= 250f
        val padding = if (height < 100f) 11f else 16f
        val gap = if (beside) 6f else 5f
        val inner = height - 2 * padding
        val stats = Stat.values().take(((inner + gap) / ((if (beside) 15f else 22f) + gap)).toInt().coerceIn(1, 4))
        val row = (inner - gap * (stats.size - 1)) / stats.size
        stats.forEachIndexed { i, stat ->
            val top = padding + i * (row + gap)
            val area = RectF(padding, top, width - padding, top + row)
            val values = history[stat] ?: History()
            if (beside) drawBeside(canvas, area, stat, values) else drawStacked(canvas, area, stat, values)
        }
    }

    /** Name, bar and number on one line. */
    private fun drawBeside(canvas: Canvas, row: RectF, stat: Stat, history: History) {
        val measure = Stats.measure(stat, history.latest)
        val alert = Stats.needsAttention(stat, history.latest)
        val label = (row.height() * .42f).coerceIn(kit.labelSize, 18f)
        val number = (row.height() * .55f).coerceIn(15f, 24f)
        val middle = row.centerY()
        val names = Stat.values().maxOf { kit.width(kit.name(it), label, kit.medium) }
        // The widest number decides, so all bars end at the same place.
        val numbers = kit.width("99.9", number, kit.bold) + 4f + kit.width("MB/s", kit.labelSize, kit.medium)
        kit.text(canvas, kit.name(stat), row.left, middle, label, kit.medium, kit.ink)
        var right = row.right
        if (measure.unit.isNotEmpty()) right -= 4f + kit.text(canvas, measure.unit, right, middle + 1f, kit.labelSize, kit.medium, kit.quiet, Paint.Align.RIGHT)
        val width = kit.text(canvas, measure.number, right, middle, number, kit.bold, if (alert) kit.warning else kit.ink, Paint.Align.RIGHT)
        if (alert) kit.warning(canvas, right - width - 11f, middle, size = 6f)
        val thickness = (row.height() * .7f).coerceIn(8f, 32f)
        drawBar(canvas, RectF(row.left + names + 12f, middle - thickness / 2, row.right - numbers - 10f, middle + thickness / 2), stat, history, alert)
    }

    /** Name and number on one line, with a thin bar underneath. */
    private fun drawStacked(canvas: Canvas, row: RectF, stat: Stat, history: History) {
        val measure = Stats.measure(stat, history.latest)
        val alert = Stats.needsAttention(stat, history.latest)
        val size = (row.height() * .5f).coerceIn(12f, 20f)
        val thickness = (row.height() * .24f).coerceIn(5f, 16f)
        val block = size * .8f + 5f + thickness
        val middle = row.centerY() - block / 2 + size * .4f
        val name = kit.text(canvas, kit.name(stat), row.left, middle, minOf(size, kit.labelSize), kit.medium, kit.quiet)
        if (alert) kit.warning(canvas, row.left + name + 10f, middle, size = 5f)
        kit.text(canvas, "${measure.number} ${measure.unit}".trim(), row.right, middle, size, kit.bold, if (alert) kit.warning else kit.ink, Paint.Align.RIGHT)
        val bottom = row.centerY() + block / 2
        drawBar(canvas, RectF(row.left, bottom - thickness, row.right, bottom), stat, history, alert)
    }

    private fun drawBar(canvas: Canvas, bar: RectF, stat: Stat, history: History, alert: Boolean) {
        val radius = bar.height() / 2
        kit.fill.color = kit.track
        canvas.drawRoundRect(bar, radius, radius, kit.fill)
        if (history.latest == null) return
        kit.fill.color = if (alert) kit.warning else kit.accent(stat)
        // Never shorter than a dot, so its rounded ends stay round.
        val filled = maxOf(bar.height(), bar.width() * history.level(stat))
        canvas.drawRoundRect(bar.left, bar.top, bar.left + filled, bar.bottom, radius, radius, kit.fill)
    }
}
