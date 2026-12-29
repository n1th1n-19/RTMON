package io.github.n1th1n19.rtmon

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/** Rounded shapes that fill up, in colours taken from the wallpaper on Android 12 and up. */
class MaterialDesign(private val kit: DrawKit) : Design {

    override fun draw(canvas: Canvas, width: Float, height: Float, history: Map<Stat, History>) {
        val count = if (height < 100f && width < 250f) 2 else 4
        val columns = if (width >= height * 1.4f) count else 2
        val rows = count / columns
        val cellWidth = (width - 2 * PADDING - GAP * (columns - 1)) / columns
        val cellHeight = (height - 2 * PADDING - GAP * (rows - 1)) / rows
        Stat.values().take(count).forEachIndexed { i, stat ->
            val left = PADDING + i % columns * (cellWidth + GAP)
            val top = PADDING + i / columns * (cellHeight + GAP)
            drawCell(canvas, RectF(left, top, left + cellWidth, top + cellHeight), stat, history[stat] ?: History())
        }
    }

    private fun drawCell(canvas: Canvas, cell: RectF, stat: Stat, history: History) {
        val measure = Stats.measure(stat, history.latest)
        val alert = Stats.needsAttention(stat, history.latest)
        val level = history.level(stat)
        val tall = cell.height() > cell.width() * 1.3f
        val radius = minOf(cell.width(), cell.height()) / 2
        val ink = kit.color(R.color.material_ink)

        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(cell, radius, radius, Path.Direction.CW) })
        canvas.drawColor(kit.color(R.color.material_track))
        kit.fill.color = kit.color(if (alert) R.color.material_alert else R.color.material_fill)
        if (tall) canvas.drawRect(cell.left, cell.bottom - cell.height() * level, cell.right, cell.bottom, kit.fill)
        else canvas.drawRect(cell.left, cell.top, cell.left + cell.width() * level, cell.bottom, kit.fill)
        canvas.restore()

        val x = cell.centerX()
        val small = if (tall) kit.labelSize else maxOf(kit.labelSize, cell.height() * .11f)
        if (tall) {
            val number = measure.number.removeSuffix("%")
            val size = kit.fit("100", 26f, kit.bold, cell.width() * .78f)
            val top = cell.top + size * .5f + 14f
            kit.text(canvas, number, x, top, size, kit.bold, ink, Paint.Align.CENTER)
            // A short cell has no room for both the unit and the triangle.
            if (!alert || cell.height() > 110f) kit.text(canvas, kit.unit(measure), x, top + size * .4f + small * .8f, small, kit.medium, ink, Paint.Align.CENTER)
            val label = cell.bottom - small * 1.6f
            kit.text(canvas, kit.name(stat), x, label, small * 1.1f, kit.medium, ink, Paint.Align.CENTER)
            if (alert) kit.warning(canvas, x, label - small * if (cell.height() > 110f) 1.6f else 1.2f, ink, size = if (cell.height() > 110f) 7f else 5f)
        } else {
            val size = kit.fit("100%", cell.height() * .3f, kit.bold, cell.width() * .68f).coerceAtLeast(14f)
            val middle = cell.centerY() - small * .5f
            kit.text(canvas, measure.number, x, middle, size, kit.bold, ink, Paint.Align.CENTER)
            val label = measure.unit.ifEmpty { kit.name(stat) }
            kit.text(canvas, label, x, middle + size * .42f + small * .75f, small, kit.medium, ink, Paint.Align.CENTER)
            if (alert) kit.warning(canvas, x, middle - size * .5f - 6f, ink, size = 4.5f)
        }
    }

    private companion object {
        const val PADDING = 12f
        const val GAP = 8f
    }
}
