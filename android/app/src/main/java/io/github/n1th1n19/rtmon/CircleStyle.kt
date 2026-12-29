package io.github.n1th1n19.rtmon

import android.content.Context

/** The looks a circle widget can have. Names are saved on the phone, so never rename one. */
enum class CircleStyle(val title: Int) {
    DOT_RING(R.string.circle_dot_ring),
    RING(R.string.circle_ring),
    GAUGE(R.string.circle_gauge),
    SEGMENTS(R.string.circle_segments),
    LIQUID(R.string.circle_liquid),
    PIE(R.string.circle_pie),
    PULSE(R.string.circle_pulse),
    ICON(R.string.circle_icon),
    REV_COUNTER(R.string.circle_rev_counter),
    DIGITAL_DIAL(R.string.circle_digital_dial),
}

/** What one circle widget shows. */
data class CircleLook(val style: CircleStyle, val stat: Stat)

/** Remembers the look of each circle widget. */
class CircleStore(context: Context) {
    private val prefs = context.getSharedPreferences("circles", Context.MODE_PRIVATE)

    /** The last look chosen. New circles start with it. */
    var next: CircleLook
        get() = read(KEY_NEXT) ?: CircleLook(CircleStyle.DOT_RING, Stat.CPU)
        set(look) = write(KEY_NEXT, look)

    /** A new widget keeps the look it starts with, whatever is chosen for others later. */
    fun lookOf(widgetId: Int): CircleLook = read(widgetId.toString()) ?: next.also { write(widgetId.toString(), it) }

    fun set(widgetId: Int, look: CircleLook) = write(widgetId.toString(), look)

    fun forget(widgetIds: IntArray) = prefs.edit().apply { widgetIds.forEach { remove(it.toString()) } }.apply()

    private fun write(key: String, look: CircleLook) =
        prefs.edit().putString(key, "${look.style.name},${look.stat.name}").apply()

    private fun read(key: String): CircleLook? {
        val names = prefs.getString(key, null)?.split(",") ?: return null
        val style = CircleStyle.values().find { it.name == names[0] } ?: return null
        val stat = Stat.values().find { it.name == names.getOrNull(1) } ?: return null
        return CircleLook(style, stat)
    }

    private companion object {
        const val KEY_NEXT = "next"
    }
}
