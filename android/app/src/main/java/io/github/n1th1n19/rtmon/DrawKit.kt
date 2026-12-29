package io.github.n1th1n19.rtmon

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat

/** Colours, fonts and shapes that the designs share. Sizes are in dp. */
class DrawKit(private val context: Context) {

    val led: Typeface = ResourcesCompat.getFont(context, R.font.doto_round_black) ?: Typeface.MONOSPACE
    val wide: Typeface = ResourcesCompat.getFont(context, R.font.saira_expanded_digits) ?: Typeface.DEFAULT_BOLD
    val condensed: Typeface = ResourcesCompat.getFont(context, R.font.saira_condensed_bold) ?: Typeface.DEFAULT_BOLD
    val medium: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    val bold: Typeface = Typeface.DEFAULT_BOLD

    val ink = color(R.color.widget_ink)
    val quiet = color(R.color.widget_label)
    val track = color(R.color.widget_track)
    val warning = color(R.color.widget_warning)

    /** Colour behind the drawing, for marks that need to look cut out. */
    var surface = color(R.color.widget_background)

    /** Follows the phone's text size, within what a widget can fit. */
    val labelSize = 12f * context.resources.configuration.fontScale.coerceIn(1f, 1.3f)

    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        fontFeatureSettings = "tnum"
    }
    private val capMiddles = mutableMapOf<Typeface, Float>()

    fun color(id: Int) = ContextCompat.getColor(context, id)

    fun accent(stat: Stat) = color(
        when (stat) {
            Stat.CPU -> R.color.stat_cpu
            Stat.RAM -> R.color.stat_ram
            Stat.BATTERY -> R.color.stat_battery
            Stat.NETWORK -> R.color.stat_network
        }
    )

    fun name(stat: Stat): String = context.getString(
        when (stat) {
            Stat.CPU -> R.string.label_cpu
            Stat.RAM -> R.string.label_ram
            Stat.BATTERY -> R.string.label_battery
            Stat.NETWORK -> R.string.label_network
        }
    )

    /** The unit to print next to a number that has its own percent sign removed. */
    fun unit(measure: Measure) =
        if (measure.number == Stats.UNKNOWN) "" else measure.unit.ifEmpty { "%" }

    fun width(text: String, size: Float, face: Typeface): Float {
        textPaint.typeface = face
        textPaint.textSize = size
        return textPaint.measureText(text)
    }

    /** Largest size up to [size] at which [text] fits in [room]. */
    fun fit(text: String, size: Float, face: Typeface, room: Float): Float =
        size * minOf(1f, room / width(text, size, face))

    /** Draws [text] with its digits centred on [middle], and returns its width. */
    fun text(
        canvas: Canvas, text: String, x: Float, middle: Float, size: Float, face: Typeface, color: Int,
        align: Paint.Align = Paint.Align.LEFT
    ): Float {
        val width = width(text, size, face)
        textPaint.color = color
        val left = when (align) {
            Paint.Align.LEFT -> x
            Paint.Align.CENTER -> x - width / 2
            Paint.Align.RIGHT -> x - width
        }
        canvas.drawText(text, left, middle + capMiddle(face) * size, textPaint)
        return width
    }

    /** Distance from the middle of a digit down to the baseline, for text of size 1. */
    private fun capMiddle(face: Typeface) = capMiddles.getOrPut(face) {
        val bounds = Rect()
        Paint().apply { typeface = face; textSize = 200f }.getTextBounds("0", 0, 1, bounds)
        -(bounds.top + bounds.bottom) / 400f
    }

    /** Red never stands alone: this triangle marks the warning too. */
    fun warning(canvas: Canvas, x: Float, middle: Float, color: Int = warning, size: Float = 7f) {
        fill.color = color
        canvas.drawPath(Path().apply {
            moveTo(x, middle - size)
            lineTo(x + size * 1.15f, middle + size * .86f)
            lineTo(x - size * 1.15f, middle + size * .86f)
            close()
        }, fill)
        stroke.color = surface
        stroke.strokeWidth = size * .23f
        stroke.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(x, middle - size * .3f, x, middle + size * .17f, stroke)
        canvas.drawPoint(x, middle + size * .54f, stroke)
    }

    /** Part of a circle. Angles are clockwise from 3 o'clock. */
    fun arc(
        canvas: Canvas, x: Float, y: Float, radius: Float, start: Float, sweep: Float, thickness: Float, color: Int,
        cap: Paint.Cap = Paint.Cap.ROUND
    ) {
        if (sweep <= 0f) return
        stroke.color = color
        stroke.strokeWidth = thickness
        stroke.strokeCap = cap
        canvas.drawArc(RectF(x - radius, y - radius, x + radius, y + radius), start, sweep, false, stroke)
    }
}

/** How full a gauge is, 0 to 1. Network has no maximum, so it compares with its own recent peak. */
fun History.level(stat: Stat): Float {
    val max = if (stat == Stat.NETWORK) scale(NETWORK_FLOOR) else 100f
    return ((latest ?: 0f) / max).coerceIn(0f, 1f)
}

const val NETWORK_FLOOR = 64f * 1024f
