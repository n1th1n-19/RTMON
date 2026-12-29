package io.github.n1th1n19.rtmon

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.sqrt

/**
 * Draws a widget's content as one image.
 *
 * Launchers ignore a widget's custom font in normal text views, and rings and dot
 * graphs have no text view at all, so everything is drawn here. Designs work in dp;
 * the canvas is scaled to pixels.
 */
class WidgetRenderer(private val context: Context) {

    private val density = context.resources.displayMetrics.density
    private val kit = DrawKit(context)
    private val compact = CompactDesign(kit)
    private val circle by lazy { CircleDesign(kit) }
    private val panels by lazy { PanelDesign(context, kit) }
    private val players by lazy { PlayerDesign(context, kit) }
    private val designs = mutableMapOf<WidgetStyle, Design>()

    /** [maxPixels] keeps the update under Android's memory limit for widget images. */
    fun render(
        style: WidgetStyle, widthDp: Float, heightDp: Float, history: Map<Stat, History>, maxPixels: Int
    ): Bitmap = image(widthDp, heightDp, maxPixels) { draw(it, style, widthDp, heightDp, history) }

    fun renderCircle(look: CircleLook, sizeDp: Float, history: Map<Stat, History>, maxPixels: Int): Bitmap =
        image(sizeDp, sizeDp, maxPixels) { draw(it, look, sizeDp, history) }

    fun renderPanel(panel: Panel, widthDp: Float, heightDp: Float, readings: Readings, maxPixels: Int): Bitmap =
        image(widthDp, heightDp, maxPixels) { draw(it, panel, widthDp, heightDp, readings) }

    // The same drawings, straight onto a canvas that is already scaled to dp. The app's own pages use these.

    fun draw(canvas: Canvas, style: WidgetStyle, widthDp: Float, heightDp: Float, history: Map<Stat, History>) {
        kit.surface = kit.color(style.backgroundColor)
        val design = if (heightDp < COMPACT_HEIGHT) compact else designs.getOrPut(style) { style.design(kit) }
        design.draw(canvas, widthDp, heightDp, history)
    }

    fun draw(canvas: Canvas, look: CircleLook, sizeDp: Float, history: Map<Stat, History>) =
        circle.draw(canvas, sizeDp, look, history[look.stat] ?: History())

    fun draw(canvas: Canvas, panel: Panel, widthDp: Float, heightDp: Float, readings: Readings) {
        if (!panel.shape.isPlayer) return panels.draw(canvas, widthDp, heightDp, panel, readings)
        kit.surface = kit.color(panel.backgroundColor)
        players.draw(canvas, widthDp, heightDp, panel, readings.song)
    }

    private fun image(widthDp: Float, heightDp: Float, maxPixels: Int, draw: (Canvas) -> Unit): Bitmap {
        val scale = density * minOf(1f, sqrt(maxPixels / (widthDp * heightDp * density * density)))
        val bitmap = Bitmap.createBitmap(
            (widthDp * scale).toInt().coerceAtLeast(1),
            (heightDp * scale).toInt().coerceAtLeast(1),
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)
        draw(canvas)
        return bitmap
    }

    private companion object {
        const val COMPACT_HEIGHT = 56f
    }
}

/** One look for the main widget. It has to work at every size from 110 x 56 dp up. */
interface Design {
    fun draw(canvas: Canvas, width: Float, height: Float, history: Map<Stat, History>)
}

/** Very flat widgets, as some launchers make in landscape: just names and numbers. */
class CompactDesign(private val kit: DrawKit) : Design {
    override fun draw(canvas: Canvas, width: Float, height: Float, history: Map<Stat, History>) {
        val stats = if (width >= 250f) Stat.values().toList() else listOf(Stat.CPU, Stat.RAM)
        val cell = (width - 20f) / stats.size
        stats.forEachIndexed { i, stat ->
            val x = 10f + (i + .5f) * cell
            val measure = Stats.measure(stat, history[stat]?.latest)
            val alert = Stats.needsAttention(stat, history[stat]?.latest)
            val label = measure.unit.ifEmpty { kit.name(stat) }
            val labelWidth = kit.text(canvas, label, x, height * .3f, 11f, kit.medium, kit.quiet, Paint.Align.CENTER)
            if (alert) kit.warning(canvas, x + labelWidth / 2 + 8f, height * .3f, size = 4.5f)
            val size = kit.fit("100%", 15f, kit.bold, cell - 4f)
            kit.text(canvas, measure.number, x, height * .68f, size, kit.bold, if (alert) kit.warning else kit.ink, Paint.Align.CENTER)
        }
    }
}
