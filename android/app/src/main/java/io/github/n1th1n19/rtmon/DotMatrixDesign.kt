package io.github.n1th1n19.rtmon

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.roundToInt

/** Black and white LED numbers with graphs made of dots. */
class DotMatrixDesign(private val kit: DrawKit) : Design {

    override fun draw(canvas: Canvas, width: Float, height: Float, history: Map<Stat, History>) {
        val padding = if (height < 100f) 14f else 16f
        val rows = if (height < 100f) 1 else 2
        val columns = 2
        val cellWidth = (width - 2 * padding - GAP) / columns
        val cellHeight = (height - 2 * padding - GAP * (rows - 1)) / rows
        // One size for all four numbers, so none looks more important.
        val layout = when {
            cellHeight >= 100f -> Layout.GRAPH_BELOW
            cellWidth >= 110f -> Layout.GRAPH_BESIDE
            else -> Layout.NO_GRAPH
        }
        val room = if (layout == Layout.GRAPH_BESIDE) cellWidth * .5f else cellWidth
        val size = kit.fit("100%", (cellHeight * if (layout == Layout.GRAPH_BELOW) .28f else .5f).coerceIn(20f, 48f), kit.led, room)

        Stat.values().take(rows * columns).forEachIndexed { i, stat ->
            val left = padding + i % columns * (cellWidth + GAP)
            val top = padding + i / columns * (cellHeight + GAP)
            drawCell(canvas, RectF(left, top, left + cellWidth, top + cellHeight), stat, history[stat] ?: History(), size, room, layout)
        }
    }

    private fun drawCell(
        canvas: Canvas, cell: RectF, stat: Stat, history: History, size: Float, room: Float, layout: Layout
    ) {
        val measure = Stats.measure(stat, history.latest)
        val alert = Stats.needsAttention(stat, history.latest)
        val labelMiddle = cell.top + kit.labelSize / 2
        val label = if (measure.unit.isEmpty()) kit.name(stat) else "${kit.name(stat)} ${measure.unit}"
        val labelSize = kit.fit(label, kit.labelSize, kit.medium, room)
        val labelWidth = kit.text(canvas, label, cell.left, labelMiddle, labelSize, kit.medium, kit.quiet)
        if (alert) kit.warning(canvas, cell.left + labelWidth + 12f, labelMiddle, size = 6f)
        val numberMiddle = if (layout == Layout.GRAPH_BELOW) cell.top + kit.labelSize + 8f + size * .4f else cell.bottom - size * .4f
        kit.text(canvas, measure.number, cell.left, numberMiddle, size, kit.led, if (alert) kit.warning else kit.ink)
        when (layout) {
            Layout.GRAPH_BESIDE -> drawDots(canvas, RectF(cell.left + room + 6f, cell.top, cell.right, cell.bottom), stat, history, alert)
            Layout.GRAPH_BELOW -> drawDots(canvas, RectF(cell.left, numberMiddle + size * .4f + 8f, cell.right, cell.bottom), stat, history, alert)
            Layout.NO_GRAPH -> Unit
        }
    }

    private fun drawDots(canvas: Canvas, area: RectF, stat: Stat, history: History, alert: Boolean) {
        val step = (area.height() / 9f).coerceIn(5f, 9f)
        val columns = (area.width() / step).toInt().coerceAtMost(History.SIZE)
        val rows = (area.height() / step).toInt()
        val max = if (stat == Stat.NETWORK) history.scale(NETWORK_FLOOR) else 100f
        kit.stroke.strokeCap = Paint.Cap.ROUND
        kit.stroke.strokeWidth = step * .72f
        for (column in 0 until columns) {
            val value = history.points.getOrNull(history.points.size - columns + column)
            // Any reading lights at least one dot, so zero looks different from a gap.
            val lit = if (value == null) 0 else (value / max * rows).roundToInt().coerceIn(1, rows)
            for (row in 0 until rows) {
                kit.stroke.color = if (row >= lit) kit.color(R.color.widget_dot_off) else if (alert) kit.warning else kit.ink
                canvas.drawPoint(area.right - (columns - column - .5f) * step, area.bottom - (row + .5f) * step, kit.stroke)
            }
        }
    }

    private enum class Layout { GRAPH_BESIDE, GRAPH_BELOW, NO_GRAPH }

    private companion object {
        const val GAP = 14f
    }
}
