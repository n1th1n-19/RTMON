package io.github.n1th1n19.rtmon

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.content.ContextCompat

/** The filters on the Widgets page. */
enum class Group(val title: Int) {
    ALL(R.string.group_all),
    LARGE(R.string.group_large),
    CIRCLES(R.string.group_circles),
    SMALL(R.string.group_small),
    WIDE(R.string.group_wide),
    MUSIC(R.string.group_music),
}

/** A widget the app can add. [key] is saved while the app is in the background. */
sealed class Offer(val key: String, val title: Int, val group: Group, val cells: Pair<Int, Int>) {

    class Main(val style: WidgetStyle) : Offer("main,${style.name}", style.title, Group.LARGE, 4 to 2)

    class Circle(val look: CircleLook) : Offer("circle,${look.style.name}", look.style.title, Group.CIRCLES, 2 to 2)

    class Extra(val panel: Panel) : Offer(
        "extra,${panel.name}", panel.title,
        when (panel.shape) {
            PanelShape.CLOCK -> Group.LARGE
            PanelShape.STRIP -> Group.WIDE
            PanelShape.SMALL, PanelShape.SQUARE -> Group.SMALL
            else -> Group.MUSIC
        },
        when (panel.shape) {
            PanelShape.CLOCK, PanelShape.PLAYER_LARGE -> 4 to 2
            PanelShape.STRIP, PanelShape.PLAYER_STRIP -> 4 to 1
            PanelShape.SMALL, PanelShape.PLAYER_SMALL -> 2 to 1
            PanelShape.SQUARE, PanelShape.PLAYER_SQUARE -> 2 to 2
        }
    )

    val isPlayer get() = this is Extra && panel.shape.isPlayer

    /** Whether it shows the CPU number that needs explaining on Android 8 and up. */
    val showsCpu get() = when (this) {
        is Main -> true
        is Circle -> look.stat == Stat.CPU
        is Extra -> panel.stat == Stat.CPU || panel in listOf(Panel.CIRCLE_ROW, Panel.TRIPLE_RINGS, Panel.CLOCK)
    }

    companion object {
        private fun main(style: WidgetStyle) = Main(style)
        private fun circle(style: CircleStyle, stat: Stat) = Circle(CircleLook(style, stat))
        private fun extra(panel: Panel) = Extra(panel)

        /**
         * Every widget, in an order that fills a grid of two columns without holes:
         * a 2×2 widget comes before the two 2×1 widgets that stand beside it.
         */
        val wall: List<Offer> = listOf(
            main(WidgetStyle.DOT_MATRIX),
            circle(CircleStyle.DOT_RING, Stat.CPU), extra(Panel.BATTERY), extra(Panel.STORAGE),
            extra(Panel.NETWORK),
            extra(Panel.PLAYER_CARD),
            main(WidgetStyle.CLUSTER),
            circle(CircleStyle.GAUGE, Stat.RAM), circle(CircleStyle.LIQUID, Stat.BATTERY),
            extra(Panel.HEATMAP_CPU),
            extra(Panel.PLAYER_COVER), extra(Panel.PLAYER_WHEEL),
            extra(Panel.CLOCK),
            extra(Panel.PILL_CPU), extra(Panel.TRIPLE_RINGS), extra(Panel.PILL_BATTERY),
            main(WidgetStyle.RACE),
            circle(CircleStyle.REV_COUNTER, Stat.CPU), circle(CircleStyle.DIGITAL_DIAL, Stat.RAM),
            extra(Panel.ODOMETER),
            main(WidgetStyle.RINGS),
            extra(Panel.PLAYER_BAR),
            extra(Panel.CORES), circle(CircleStyle.SEGMENTS, Stat.BATTERY),
            extra(Panel.CHARGE_BAR),
            main(WidgetStyle.GLASS),
            circle(CircleStyle.PULSE, Stat.NETWORK), extra(Panel.UPTIME), extra(Panel.PILL_NETWORK),
            main(WidgetStyle.TERMINAL),
            extra(Panel.CIRCLE_ROW),
            extra(Panel.PLAYER_CASSETTE),
            main(WidgetStyle.MATERIAL_YOU),
            circle(CircleStyle.PIE, Stat.RAM), circle(CircleStyle.ICON, Stat.BATTERY),
            main(WidgetStyle.FOCUS),
            extra(Panel.HEATMAP_NETWORK),
            extra(Panel.PLAYER_DOTS),
            main(WidgetStyle.BARS),
            main(WidgetStyle.CLASSIC),
            circle(CircleStyle.RING, Stat.CPU), extra(Panel.PLAYER_RECORD),
            extra(Panel.PILL_RAM), extra(Panel.PLAYER_PILL),
        )

        fun of(group: Group) = if (group == Group.ALL) wall else wall.filter { it.group == group }

        fun find(key: String?) = wall.find { it.key == key }
    }
}

/** Draws the real widgets inside the app, with the same code as on the home screen. */
class OfferPainter(private val context: Context) {
    private val renderer = WidgetRenderer(context)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** Fills [width] by [height] pixels. */
    fun draw(canvas: Canvas, offer: Offer, width: Float, height: Float, readings: Readings) {
        val scale = width / (offer.cells.first * CELL)
        val w = width / scale
        val h = height / scale
        canvas.save()
        canvas.scale(scale, scale)
        when (offer) {
            is Offer.Main -> {
                background(canvas, w, h, offer.style.backgroundColor, onWallpaper = offer.style == WidgetStyle.GLASS)
                renderer.draw(canvas, offer.style, w, h, readings.history)
            }
            is Offer.Circle -> renderer.draw(canvas, offer.look, minOf(w, h), readings.history)
            is Offer.Extra -> {
                if (offer.panel.background != 0) background(canvas, w, h, offer.panel.backgroundColor)
                // Without a song every design would be empty, so then the app shows an example that says so.
                val shown = if (offer.isPlayer && readings.song.title == null) readings.copy(song = SampleData.song) else readings
                renderer.draw(canvas, offer.panel, w, h, shown)
            }
        }
        canvas.restore()
    }

    private fun background(canvas: Canvas, w: Float, h: Float, color: Int, onWallpaper: Boolean = false) {
        val box = RectF(0f, 0f, w, h)
        if (onWallpaper) {
            // Glass is see-through, so it needs something behind it.
            paint.shader = android.graphics.LinearGradient(
                0f, 0f, w, h, ContextCompat.getColor(context, R.color.wallpaper_from),
                ContextCompat.getColor(context, R.color.wallpaper_to), android.graphics.Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(box, CORNER, CORNER, paint)
            paint.shader = null
        }
        paint.color = ContextCompat.getColor(context, color)
        canvas.drawRoundRect(box, CORNER, CORNER, paint)
    }

    companion object {
        /** The width of one home screen cell, in dp, that widgets are drawn for. */
        const val CELL = 82f
        const val CORNER = 28f
    }
}
