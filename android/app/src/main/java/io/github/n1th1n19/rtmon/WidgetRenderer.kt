package io.github.n1th1n19.rtmon

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import kotlin.math.sqrt

/**
 * Draws the widget's content as one image.
 *
 * Launchers ignore a widget's custom font in normal text views, so the LED numbers
 * have to be drawn here. All measurements are in dp; the canvas is scaled to pixels.
 */
class WidgetRenderer(private val context: Context) {

    private val density = context.resources.displayMetrics.density
    private val fontScale = context.resources.configuration.fontScale.coerceIn(1f, 1.3f)
    private val led: Typeface = ResourcesCompat.getFont(context, R.font.led_dot_matrix) ?: Typeface.MONOSPACE

    private val ink = color(R.color.widget_ink)
    private val warning = color(R.color.widget_warning)

    private val label = text(LABEL_DP * fontScale, Typeface.create("sans-serif-medium", Typeface.NORMAL), color(R.color.widget_label))
    private val number = text(NUMBER_DP, led, ink)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }

    /** [maxPixels] keeps the update under Android's memory limit for widget images. */
    fun render(widthDp: Float, heightDp: Float, history: Map<Stat, History>, maxPixels: Int): Bitmap {
        val wanted = widthDp * heightDp * density * density
        val scale = density * minOf(1f, sqrt(maxPixels / wanted))
        val bitmap = Bitmap.createBitmap(
            (widthDp * scale).toInt().coerceAtLeast(1),
            (heightDp * scale).toInt().coerceAtLeast(1),
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)
        drawRows(canvas, widthDp, heightDp, history)
        return bitmap
    }

    private fun drawRows(canvas: Canvas, width: Float, height: Float, history: Map<Stat, History>) {
        val stats = Stat.values()
        val rowHeight = (height - 2 * PADDING - ROW_GAP * (stats.size - 1)) / stats.size
        val beside = width >= BESIDE_MIN_WIDTH && rowHeight < BESIDE_MAX_ROW
        stats.forEachIndexed { i, stat ->
            val top = PADDING + i * (rowHeight + ROW_GAP)
            val row = RectF(PADDING, top, width - PADDING, top + rowHeight)
            val values = history[stat] ?: History()
            if (beside) drawBeside(canvas, row, stat, values) else drawStacked(canvas, row, stat, values)
        }
    }

    /** Wide, short widgets: label and number on the left, graph on the right. */
    private fun drawBeside(canvas: Canvas, row: RectF, stat: Stat, history: History) {
        val numberLeft = row.left + Stat.values().maxOf { label.measureText(name(it)) } + 8f
        val numberWidth = number.measureText("999") + 3f + label.measureText("MB/s")
        drawLabel(canvas, row.left, row.centerY(), stat)
        drawValue(canvas, numberLeft, row.centerY(), stat, history.latest, alignRight = false)
        drawGraph(canvas, RectF(numberLeft + numberWidth + 10f, row.top, row.right, row.bottom), stat, history)
    }

    /** Everything else: label and number on one line, graph underneath if there is room. */
    private fun drawStacked(canvas: Canvas, row: RectF, stat: Stat, history: History) {
        val headerHeight = minOf(HEADER_DP * fontScale, row.height())
        val middle = row.top + headerHeight / 2
        drawLabel(canvas, row.left, middle, stat)
        drawValue(canvas, row.right, middle, stat, history.latest, alignRight = true)
        val graph = RectF(row.left, row.top + headerHeight + 2f, row.right, row.bottom)
        if (graph.height() >= MIN_GRAPH) drawGraph(canvas, graph, stat, history)
    }

    private fun drawLabel(canvas: Canvas, x: Float, middle: Float, stat: Stat) =
        canvas.drawText(name(stat), x, baseline(label, middle), label)

    private fun drawValue(canvas: Canvas, x: Float, middle: Float, stat: Stat, value: Float?, alignRight: Boolean) {
        val measure = Stats.measure(stat, value)
        val alert = Stats.needsAttention(stat, value)
        val numberWidth = number.measureText(measure.number)
        val unitWidth = if (measure.unit.isEmpty()) 0f else 3f + label.measureText(measure.unit)
        val left = if (alignRight) x - numberWidth - unitWidth else x
        val base = baseline(number, middle)

        number.color = if (alert) warning else ink
        canvas.drawText(measure.number, left, base, number)
        canvas.drawText(measure.unit, left + numberWidth + 3f, base, label)
        // Red never stands alone: a triangle marks the warning too.
        if (alert) drawWarning(canvas, if (alignRight) left - 12f else left + numberWidth + 12f, middle)
    }

    private fun drawWarning(canvas: Canvas, centerX: Float, middle: Float) {
        fill.color = warning
        canvas.drawPath(Path().apply {
            moveTo(centerX, middle - 7f)
            lineTo(centerX + 8f, middle + 6f)
            lineTo(centerX - 8f, middle + 6f)
            close()
        }, fill)
        stroke.color = color(R.color.widget_background)
        stroke.strokeWidth = 1.6f
        canvas.drawLine(centerX, middle - 2f, centerX, middle + 1.2f, stroke)
        canvas.drawPoint(centerX, middle + 3.8f, stroke)
    }

    private fun drawGraph(canvas: Canvas, area: RectF, stat: Stat, history: History) {
        val max = if (stat == Stat.NETWORK) history.scale(NET_FLOOR) else 100f
        val inset = LINE_DP / 2
        val step = (area.width() - 2 * inset) / (History.SIZE - 1)
        fun x(slot: Int) = area.left + inset + slot * step
        fun y(value: Float) =
            area.bottom - inset - (area.height() - 2 * inset) * (value / max).coerceIn(0f, 1f)

        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(area, 4f, 4f, Path.Direction.CW) })
        canvas.drawColor(color(R.color.widget_graph_background))

        stroke.color = color(R.color.widget_grid)
        stroke.strokeWidth = 1f
        for (i in 1..3) {
            val lineY = area.top + area.height() * i / 4
            canvas.drawLine(area.left, lineY, area.right, lineY, stroke)
        }

        val accent = color(accent(stat))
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
            fill.color = accent
            fill.alpha = 36
            canvas.drawPath(shape, fill)
            stroke.color = accent
            stroke.strokeWidth = LINE_DP
            canvas.drawPath(line, stroke)
        }
        canvas.restore()
    }

    private fun accent(stat: Stat) = when (stat) {
        Stat.CPU -> R.color.stat_cpu
        Stat.RAM -> R.color.stat_ram
        Stat.BATTERY -> R.color.stat_battery
        Stat.NETWORK -> R.color.stat_network
    }

    private fun name(stat: Stat) = context.getString(
        when (stat) {
            Stat.CPU -> R.string.label_cpu
            Stat.RAM -> R.string.label_ram
            Stat.BATTERY -> R.string.label_battery
            Stat.NETWORK -> R.string.label_network
        }
    )

    private fun color(id: Int) = ContextCompat.getColor(context, id)

    private fun text(size: Float, face: Typeface, textColor: Int) =
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            textSize = size
            typeface = face
            color = textColor
        }

    /** Baseline that centres capital letters and digits on [middle]. */
    private fun baseline(paint: Paint, middle: Float): Float {
        val bounds = android.graphics.Rect()
        // Measured large, because text bounds are whole numbers.
        val big = Paint(paint).apply { textSize = paint.textSize * 20 }
        big.getTextBounds("0", 0, 1, bounds)
        return middle - (bounds.top + bounds.bottom) / 40f
    }

    private companion object {
        const val PADDING = 16f
        const val ROW_GAP = 6f
        const val HEADER_DP = 18f
        const val LABEL_DP = 12f
        const val NUMBER_DP = 20f
        const val LINE_DP = 2f
        const val MIN_GRAPH = 12f
        const val BESIDE_MIN_WIDTH = 250f
        const val BESIDE_MAX_ROW = 48f
        const val NET_FLOOR = 64f * 1024f
    }
}
