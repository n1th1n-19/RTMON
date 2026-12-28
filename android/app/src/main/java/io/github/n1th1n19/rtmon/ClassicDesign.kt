package io.github.n1th1n19.rtmon

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/** One line graph per stat. */
class ClassicDesign(private val kit: DrawKit) : Design {

    override fun draw(canvas: Canvas, width: Float, height: Float, history: Map<Stat, History>) {
        val padding = if (height < 100f) 12f else 16f
        val inner = height - 2 * padding
        val stats = Stat.values().take(((inner + GAP) / (MIN_ROW + GAP)).toInt().coerceIn(1, 4))
        val rowHeight = (inner - GAP * (stats.size - 1)) / stats.size
        val beside = width >= 250f && rowHeight < 48f
        stats.forEachIndexed { i, stat ->
            val top = padding + i * (rowHeight + GAP)
            val row = RectF(padding, top, width - padding, top + rowHeight)
            val values = history[stat] ?: History()
            if (beside) drawBeside(canvas, row, stat, values) else drawStacked(canvas, row, stat, values)
        }
    }

    /** Wide, short widgets: label and number on the left, graph on the right. */
    private fun drawBeside(canvas: Canvas, row: RectF, stat: Stat, history: History) {
        val numberLeft = row.left + Stat.values().maxOf { kit.width(kit.name(it), kit.labelSize, kit.medium) } + 8f
        val numberWidth = kit.width("999", NUMBER, kit.led) + 3f + kit.width("MB/s", kit.labelSize, kit.medium)
        drawLabel(canvas, row.left, row.centerY(), stat)
        drawValue(canvas, numberLeft, row.centerY(), stat, history.latest, alignRight = false)
        drawGraph(canvas, RectF(numberLeft + numberWidth + 10f, row.top, row.right, row.bottom), stat, history)
    }

    /** Everything else: label and number on one line, graph underneath if there is room. */
    private fun drawStacked(canvas: Canvas, row: RectF, stat: Stat, history: History) {
        val header = minOf(kit.labelSize * 1.5f, row.height())
        val middle = row.top + header / 2
        drawLabel(canvas, row.left, middle, stat)
        drawValue(canvas, row.right, middle, stat, history.latest, alignRight = true)
        val graph = RectF(row.left, row.top + header + 2f, row.right, row.bottom)
        if (graph.height() >= 12f) drawGraph(canvas, graph, stat, history)
    }

    private fun drawLabel(canvas: Canvas, x: Float, middle: Float, stat: Stat) =
        kit.text(canvas, kit.name(stat), x, middle, kit.labelSize, kit.medium, kit.quiet)

    private fun drawValue(canvas: Canvas, x: Float, middle: Float, stat: Stat, value: Float?, alignRight: Boolean) {
        val measure = Stats.measure(stat, value)
        val alert = Stats.needsAttention(stat, value)
        val numberWidth = kit.width(measure.number, NUMBER, kit.led)
        val unitWidth = if (measure.unit.isEmpty()) 0f else 3f + kit.width(measure.unit, kit.labelSize, kit.medium)
        val left = if (alignRight) x - numberWidth - unitWidth else x
        kit.text(canvas, measure.number, left, middle, NUMBER, kit.led, if (alert) kit.warning else kit.ink)
        kit.text(canvas, measure.unit, left + numberWidth + 3f, middle + 2f, kit.labelSize, kit.medium, kit.quiet)
        if (alert) kit.warning(canvas, if (alignRight) left - 12f else left + numberWidth + 12f, middle)
    }

    private fun drawGraph(canvas: Canvas, area: RectF, stat: Stat, history: History) {
        val max = if (stat == Stat.NETWORK) history.scale(NETWORK_FLOOR) else 100f
        val inset = LINE / 2
        val step = (area.width() - 2 * inset) / (History.SIZE - 1)
        fun x(slot: Int) = area.left + inset + slot * step
        fun y(value: Float) =
            area.bottom - inset - (area.height() - 2 * inset) * (value / max).coerceIn(0f, 1f)

        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(area, 4f, 4f, Path.Direction.CW) })
        canvas.drawColor(kit.color(R.color.widget_graph_background))
        kit.stroke.strokeCap = Paint.Cap.ROUND
        kit.stroke.color = kit.color(R.color.widget_grid)
        kit.stroke.strokeWidth = 1f
        for (i in 1..3) {
            val lineY = area.top + area.height() * i / 4
            canvas.drawLine(area.left, lineY, area.right, lineY, kit.stroke)
        }

        val accent = kit.accent(stat)
        for (run in history.runs()) {
            val line = Path()
            run.forEachIndexed { i, (slot, value) ->
                if (i == 0) line.moveTo(x(slot), y(value)) else line.lineTo(x(slot), y(value))
            }
            // A lone reading between two gaps still shows, as a dot.
            if (run.size == 1) line.lineTo(x(run[0].first) + 0.01f, y(run[0].second))
            val shape = Path(line).apply {
                lineTo(x(run.last().first), area.bottom)
                lineTo(x(run.first().first), area.bottom)
                close()
            }
            kit.fill.color = accent
            kit.fill.alpha = 36
            canvas.drawPath(shape, kit.fill)
            kit.stroke.color = accent
            kit.stroke.strokeWidth = LINE
            canvas.drawPath(line, kit.stroke)
        }
        canvas.restore()
    }

    private companion object {
        const val GAP = 6f
        const val MIN_ROW = 18f
        const val NUMBER = 20f
        const val LINE = 2f
    }
}
