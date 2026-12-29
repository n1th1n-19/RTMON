package io.github.n1th1n19.rtmon

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import kotlin.math.roundToInt

/** Green text on a black screen, in light and dark alike. */
class TerminalDesign(private val kit: DrawKit) : Design {

    private val face = Typeface.MONOSPACE
    private val text = kit.color(R.color.terminal_text)
    private val dim = kit.color(R.color.terminal_dim)
    private val warning = kit.color(R.color.terminal_warning)

    override fun draw(canvas: Canvas, width: Float, height: Float, history: Map<Stat, History>) {
        val wide = width >= 250f
        val padding = if (wide) 16f else 14f
        val stats = Stat.values().take(if (height >= 100f) 4 else 2)
        val line = minOf((height - 20f) / stats.size, 56f)
        val valueLength = if (wide) 8 else 5
        val size = minOf(line * .7f, if (wide) width / 23f else 12f).coerceIn(11f, 20f)
        val letter = kit.width("#", size, face)
        // What is left after "CPU [", "] " and the value.
        val steps = ((width - 2 * padding) / letter).toInt() - 7 - valueLength

        stats.forEachIndexed { i, stat ->
            val values = history[stat] ?: History()
            val measure = Stats.measure(stat, values.latest)
            val alert = Stats.needsAttention(stat, values.latest)
            val color = if (alert) warning else text
            val middle = height / 2 + (i - (stats.size - 1) / 2f) * line
            kit.text(canvas, kit.name(stat), padding, middle, size, face, color)
            if (steps >= 3) {
                val filled = (steps * values.level(stat)).roundToInt()
                val bar = padding + 4 * letter
                kit.text(canvas, "[" + "#".repeat(filled), bar, middle, size, face, color)
                kit.text(canvas, ".".repeat(steps - filled), bar + (1 + filled) * letter, middle, size, face, dim)
                kit.text(canvas, "]", bar + (1 + steps) * letter, middle, size, face, color)
            }
            val unit = if (wide) measure.unit else measure.unit.take(1)
            val value = kit.text(canvas, measure.number + unit, width - padding, middle, size, face, color, Paint.Align.RIGHT)
            if (alert) kit.warning(canvas, width - padding - value - 8f, middle, warning, size = 5f)
        }
    }
}
