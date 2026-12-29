package io.github.n1th1n19.rtmon

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.graphics.Typeface

/** White on see-through dark glass, so the wallpaper shows. The same in light and dark. */
class GlassDesign(private val kit: DrawKit) : Design {

    private val warning = kit.color(R.color.glass_warning)

    override fun draw(canvas: Canvas, width: Float, height: Float, history: Map<Stat, History>) {
        val columns = if (width >= 250f && height < 250f) 4 else 2
        val rows = if (columns == 4 || height < 100f) 1 else 2
        val padding = if (height < 100f) 14f else 16f
        val cellWidth = (width - 2 * padding - GAP * (columns - 1)) / columns
        val cellHeight = (height - 2 * padding - GAP * (rows - 1)) / rows
        val size = kit.fit("100%", (cellHeight * .4f).coerceIn(18f, 34f), Typeface.DEFAULT, cellWidth)
        Stat.values().take(columns * rows).forEachIndexed { i, stat ->
            val left = padding + i % columns * (cellWidth + GAP)
            val top = padding + i / columns * (cellHeight + GAP)
            drawCell(canvas, RectF(left, top, left + cellWidth, top + cellHeight), stat, history[stat] ?: History(), size)
        }
    }

    private fun drawCell(canvas: Canvas, cell: RectF, stat: Stat, history: History, size: Float) {
        val measure = Stats.measure(stat, history.latest)
        val alert = Stats.needsAttention(stat, history.latest)
        val color = if (alert) warning else Color.WHITE
        val label = "${kit.name(stat)} ${measure.unit}".trim()
        val labelSize = kit.fit(label, kit.labelSize, kit.medium, cell.width())
        val name = kit.text(canvas, label, cell.left, cell.top + kit.labelSize / 2, labelSize, kit.medium, Color.WHITE)
        if (alert) kit.warning(canvas, cell.left + name + 10f, cell.top + kit.labelSize / 2, warning, size = 6f)
        val number = cell.top + kit.labelSize + 6f + size * .4f
        kit.text(canvas, measure.number, cell.left, number, size, Typeface.DEFAULT, color)
        val graph = RectF(cell.left, number + size * .4f + 6f, cell.right, cell.bottom)
        if (graph.height() >= 12f) kit.graph(canvas, graph, stat, history, color, thickness = 1.5f, shade = 0)
    }

    private companion object {
        const val GAP = 14f
    }
}
