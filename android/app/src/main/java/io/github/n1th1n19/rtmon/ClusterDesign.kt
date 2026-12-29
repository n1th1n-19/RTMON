package io.github.n1th1n19.rtmon

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** A digital car dashboard: thin rings, a glowing arc, a scale and a redline. */
class ClusterDesign(private val kit: DrawKit) : Design {

    private val hairline = kit.color(R.color.cluster_hairline)
    private val track = kit.color(R.color.cluster_track)

    override fun draw(canvas: Canvas, width: Float, height: Float, history: Map<Stat, History>) {
        fun of(stat: Stat) = history[stat] ?: History()
        when {
            height < 100f -> drawBar(canvas, width, height, Stat.CPU, of(Stat.CPU))
            width >= 250f && width >= height * 1.4f -> {
                val radius = minOf(height / 2 - 8f, width * .2f)
                val x = radius + maxOf(6f, (height - 2 * radius) / 5)
                drawDial(canvas, x, height / 2, radius, Stat.CPU, of(Stat.CPU))
                drawDial(canvas, width - x, height / 2, radius, Stat.BATTERY, of(Stat.BATTERY))
                drawCentre(canvas, width / 2, height / 2, width - 2 * (x + radius) - 8f, history)
            }
            width >= 250f && height >= 250f -> {
                val radius = minOf(width, height) / 4 - 7f
                Stat.values().forEachIndexed { i, stat ->
                    drawDial(canvas, width * (.25f + .5f * (i % 2)), height * (.25f + .5f * (i / 2)), radius, stat, of(stat))
                }
            }
            else -> drawDial(canvas, width / 2, height / 2, minOf(width, height) / 2 - 5f, Stat.CPU, of(Stat.CPU))
        }
    }

    fun drawDial(canvas: Canvas, x: Float, y: Float, radius: Float, stat: Stat, history: History) {
        val measure = Stats.measure(stat, history.latest)
        val alert = Stats.needsAttention(stat, history.latest)
        fun disc(r: Float, color: Int) {
            kit.fill.color = color
            canvas.drawCircle(x, y, r, kit.fill)
            kit.arc(canvas, x, y, r, 0f, 360f, 1f, hairline)
        }
        disc(radius, kit.color(R.color.cluster_face))

        // Network has no fixed maximum, so its dial has no numbers and no redline.
        val scaled = stat != Stat.NETWORK
        val scale = radius * .74f
        kit.arc(canvas, x, y, scale, START, SWEEP, 1f, hairline, Paint.Cap.BUTT)
        for (i in 0..20) {
            val angle = Math.toRadians((START + SWEEP * i / 20).toDouble())
            val dx = cos(angle).toFloat()
            val dy = sin(angle).toFloat()
            val inner = scale - radius * if (i % 4 == 0) .06f else .035f
            kit.stroke.color = if (i % 4 == 0) kit.ink else hairline
            kit.stroke.strokeWidth = if (i % 4 == 0) 1.5f else 1f
            canvas.drawLine(x + dx * scale, y + dy * scale, x + dx * inner, y + dy * inner, kit.stroke)
            if (scaled && i % 4 == 0) {
                kit.text(canvas, "${i * 5}", x + dx * radius * .865f, y + dy * radius * .865f, radius * if (i == 20) .115f else .16f, kit.medium, kit.quiet, Paint.Align.CENTER)
            }
        }
        if (stat == Stat.BATTERY) kit.arc(canvas, x, y, scale, START, SWEEP * .15f, 3f, kit.warning, Paint.Cap.BUTT)
        else if (scaled) kit.arc(canvas, x, y, scale, START + SWEEP * .9f, SWEEP * .1f, 3f, kit.warning, Paint.Cap.BUTT)

        val arc = radius * .62f
        val thickness = radius * .085f
        kit.arc(canvas, x, y, arc, START, SWEEP, thickness, track, Paint.Cap.BUTT)
        gradient(stat, alert, x - radius * .5f, y + radius * .6f, x + radius * .3f, y - radius * .6f) {
            kit.arc(canvas, x, y, arc, START, SWEEP * history.level(stat), thickness, kit.ink, Paint.Cap.BUTT)
        }

        val inside = radius * .53f
        disc(inside, kit.color(R.color.cluster_disc))
        val size = kit.fit("100", radius * .42f, kit.wide, inside * 1.6f)
        kit.text(canvas, measure.number.removeSuffix("%"), x, y - radius * .05f, size, kit.wide, if (alert) kit.warning else kit.ink, Paint.Align.CENTER)
        val unit = maxOf(radius * .17f, 11f)
        kit.text(canvas, kit.unit(measure), x, y + radius * .27f, unit, kit.medium, kit.quiet, Paint.Align.CENTER)
        if (alert) kit.warning(canvas, x, y - radius * .37f, size = radius * .075f)
        kit.text(canvas, kit.name(stat), x, y + radius * .82f, maxOf(radius * .18f, 12f), kit.bold, kit.ink, Paint.Align.CENTER)
    }

    /** For one-cell circles: no scale, just the arc and the number. */
    fun drawSmallDial(canvas: Canvas, x: Float, y: Float, radius: Float, stat: Stat, history: History) {
        val measure = Stats.measure(stat, history.latest)
        val alert = Stats.needsAttention(stat, history.latest)
        fun disc(r: Float, color: Int) {
            kit.fill.color = color
            canvas.drawCircle(x, y, r, kit.fill)
            kit.arc(canvas, x, y, r, 0f, 360f, 1f, hairline)
        }
        disc(radius, kit.color(R.color.cluster_face))
        val arc = radius * .84f
        kit.arc(canvas, x, y, arc, START, SWEEP, radius * .13f, track, Paint.Cap.BUTT)
        gradient(stat, alert, x - radius * .5f, y + radius * .6f, x + radius * .3f, y - radius * .6f) {
            kit.arc(canvas, x, y, arc, START, SWEEP * history.level(stat), radius * .13f, kit.ink, Paint.Cap.BUTT)
        }
        disc(radius * .7f, kit.color(R.color.cluster_disc))
        val number = measure.number.removeSuffix("%")
        val size = kit.fit(number, radius * .5f, kit.wide, radius * 1.15f)
        kit.text(canvas, number, x, y - radius * .04f, size, kit.wide, if (alert) kit.warning else kit.ink, Paint.Align.CENTER)
        val name = measure.unit.ifEmpty { kit.name(stat) }
        kit.text(canvas, name, x, y + radius * .38f, radius * .29f, kit.medium, kit.quiet, Paint.Align.CENTER)
        if (alert) kit.warning(canvas, x, y - radius * .45f, size = radius * .11f)
    }

    /** RAM above network, between the two dials. */
    private fun drawCentre(canvas: Canvas, x: Float, y: Float, room: Float, history: Map<Stat, History>) {
        // Short widgets have no room for a third line, so network shows its unit as its name.
        val short = y < 70f
        val offset = if (short) y * .48f else 36f
        listOf(Stat.RAM to y - offset, Stat.NETWORK to y + offset).forEach { (stat, middle) ->
            val value = history[stat]?.latest
            val measure = Stats.measure(stat, value)
            val alert = Stats.needsAttention(stat, value)
            val name = if (short) measure.unit.ifEmpty { kit.name(stat) } else kit.name(stat)
            val label = kit.fit(name, kit.labelSize, kit.medium, room)
            val number = if (short) middle + 8f else middle
            kit.text(canvas, name, x, number - if (short) 17f else 20f, label, kit.medium, kit.quiet, Paint.Align.CENTER)
            val size = kit.fit("99.9", 20f, kit.wide, room)
            kit.text(canvas, measure.number.removeSuffix("%"), x, number, size, kit.wide, if (alert) kit.warning else kit.ink, Paint.Align.CENTER)
            if (short) {
                if (alert) kit.warning(canvas, x + kit.width(name, label, kit.medium) / 2 + 8f, number - 17f, size = 5f)
                return@forEach
            }
            if (alert) kit.warning(canvas, x, middle + 19f, size = 6f)
            else kit.text(canvas, kit.unit(measure), x, middle + 18f, label, kit.medium, kit.quiet, Paint.Align.CENTER)
        }
        kit.stroke.color = hairline
        kit.stroke.strokeWidth = 1f
        canvas.drawLine(x - room / 2, y, x + room / 2, y, kit.stroke)
    }

    /** The smallest sizes: a number over a row of slanted segments. */
    private fun drawBar(canvas: Canvas, width: Float, height: Float, stat: Stat, history: History) {
        val alert = Stats.needsAttention(stat, history.latest)
        val measure = Stats.measure(stat, history.latest)
        val left = 16f
        val right = width - 16f
        val barHeight = (height * .17f).coerceIn(7f, 14f)
        val barTop = height - barHeight - height * .18f
        val middle = barTop / 2 + 2f
        val size = minOf(26f, barTop * .62f)
        val labelWidth = kit.text(canvas, kit.name(stat), left, middle, kit.labelSize * 1.15f, kit.medium, kit.quiet)
        if (alert) kit.warning(canvas, left + labelWidth + 13f, middle)
        val unit = kit.text(canvas, "%", right, middle + size * .15f, kit.labelSize * 1.15f, kit.medium, kit.quiet, Paint.Align.RIGHT)
        kit.text(canvas, measure.number.removeSuffix("%"), right - unit - 4f, middle, size, kit.wide, if (alert) kit.warning else kit.ink, Paint.Align.RIGHT)

        drawSegments(canvas, left, right, barTop, barHeight, 8f, stat, history.level(stat), alert)
    }

    /** A row of slanted segments, [spacing] apart, lit up to [level]. */
    fun drawSegments(
        canvas: Canvas, left: Float, right: Float, barTop: Float, barHeight: Float, spacing: Float,
        stat: Stat, level: Float, alert: Boolean
    ) {
        val count = ((right - left) / spacing).toInt()
        val slant = barHeight * .35f
        val step = (right - left - slant + 2f) / count
        val on = Path()
        val off = Path()
        for (i in 0 until count) {
            val x = left + i * step
            (if (i < (count * level).roundToInt()) on else off).apply {
                moveTo(x + slant, barTop)
                lineTo(x + slant + step - 2f, barTop)
                lineTo(x + step - 2f, barTop + barHeight)
                lineTo(x, barTop + barHeight)
                close()
            }
        }
        kit.fill.color = track
        canvas.drawPath(off, kit.fill)
        gradient(stat, alert, left, 0f, right, 0f) { canvas.drawPath(on, kit.fill) }
    }

    /** Runs [draw] with a two-colour gradient on both paints. Alerts are plain red. */
    private fun gradient(stat: Stat, alert: Boolean, x0: Float, y0: Float, x1: Float, y1: Float, draw: () -> Unit) {
        val battery = stat == Stat.BATTERY
        val from = if (alert) kit.warning else kit.color(if (battery) R.color.cluster_battery_from else R.color.cluster_load_from)
        val to = if (alert) kit.warning else kit.color(if (battery) R.color.cluster_battery_to else R.color.cluster_load_to)
        val shader = LinearGradient(x0, y0, x1, y1, intArrayOf(from, to), floatArrayOf(0f, .6f), Shader.TileMode.CLAMP)
        kit.fill.color = to
        kit.fill.shader = shader
        kit.stroke.shader = shader
        draw()
        kit.fill.shader = null
        kit.stroke.shader = null
    }

    private companion object {
        const val START = 135f
        const val SWEEP = 270f
    }
}
