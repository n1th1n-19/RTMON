package io.github.n1th1n19.rtmon

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** A race car's instruments: rev counters with a needle, odometer wheels and shift lights. */
class RaceDesign(private val kit: DrawKit) : Design {

    private val face = kit.color(R.color.race_face)
    private val rim = kit.color(R.color.race_rim)
    private val wheel = kit.color(R.color.race_wheel)
    private val needle = kit.color(R.color.race_needle)

    override fun draw(canvas: Canvas, width: Float, height: Float, history: Map<Stat, History>) {
        fun of(stat: Stat) = history[stat] ?: History()
        when {
            height < 100f -> drawStrip(canvas, width, height, Stat.CPU, of(Stat.CPU))
            width >= 250f && width >= height * 1.4f -> {
                val radius = minOf(height / 2 - 10f, width * .23f)
                val x = radius + 12f
                drawDial(canvas, x, height / 2, radius, Stat.CPU, of(Stat.CPU))
                val left = x + radius + 11f
                if (height < 140f) drawRows(canvas, left, width - 14f, height, history)
                else drawSide(canvas, left, width - 11f, height, history)
            }
            width >= 250f && height >= 250f -> {
                val radius = minOf(width, height) / 4 - 8f
                Stat.values().forEachIndexed { i, stat ->
                    drawDial(canvas, width * (.25f + .5f * (i % 2)), height * (.25f + .5f * (i / 2)), radius, stat, of(stat))
                }
            }
            else -> drawDial(canvas, width / 2, height / 2, minOf(width, height) / 2 - 8f, Stat.CPU, of(Stat.CPU))
        }
    }

    /** RAM and battery dials over the network odometer. */
    private fun drawSide(canvas: Canvas, left: Float, right: Float, height: Float, history: Map<Stat, History>) {
        val cell = (right - left) / 2
        val radius = minOf(cell / 2 - 3f, height * .21f)
        val label = kit.labelSize
        val gap = (height - 2 * radius - label - 30f) / 4
        listOf(Stat.RAM, Stat.BATTERY).forEachIndexed { i, stat ->
            val x = left + (i + .5f) * cell
            drawSmallDial(canvas, x, gap + radius, radius, stat, history[stat] ?: History())
            val name = kit.name(stat)
            val size = kit.fit(name, label, kit.condensed, cell - 4f)
            kit.text(canvas, name, x, gap * 1.6f + 2 * radius + label / 2, size, kit.condensed, kit.ink, Paint.Align.CENTER)
        }
        drawNetwork(canvas, left + 2f, right - 3f, height - gap - 15f, 30f, history[Stat.NETWORK] ?: History())
    }

    /** Short widgets have no height for more dials, so the other stats are only wheels. */
    private fun drawRows(canvas: Canvas, left: Float, right: Float, height: Float, history: Map<Stat, History>) {
        val row = (height - 16f) / 3
        listOf(Stat.RAM, Stat.BATTERY).forEachIndexed { i, stat ->
            val value = history[stat]?.latest
            val alert = Stats.needsAttention(stat, value)
            val middle = 8f + (i + .5f) * row
            val unit = kit.width("KB/s", UNIT, kit.condensed)
            val name = kit.text(canvas, kit.name(stat), left, middle, kit.labelSize, kit.condensed, kit.ink)
            if (alert) kit.warning(canvas, left + name + 8f, middle, size = 4.5f)
            drawWheels(canvas, digits(stat, value), right - unit - 4f, middle, minOf(row - 6f, 22f), Paint.Align.RIGHT)
            if (value != null) kit.text(canvas, "%", right - unit, middle, UNIT, kit.condensed, kit.quiet)
        }
        drawNetwork(canvas, left, right, 8f + 2.5f * row, minOf(row - 6f, 22f), history[Stat.NETWORK] ?: History())
    }

    private fun drawNetwork(canvas: Canvas, left: Float, right: Float, middle: Float, size: Float, history: History) {
        // The unit keeps its room, so the wheels stay put when it changes.
        val unit = kit.width("KB/s", UNIT, kit.condensed)
        kit.text(canvas, Stats.measure(Stat.NETWORK, history.latest).unit, right - unit, middle, UNIT, kit.condensed, kit.quiet)
        val digits = digits(Stat.NETWORK, history.latest)
        val wheels = right - unit - 4f
        val name = kit.name(Stat.NETWORK)
        val label = kit.labelSize.coerceAtMost(14f)
        val room = wheels - left - 6f - kit.width(name, label, kit.condensed)
        val fitted = size * minOf(1f, room / wheelsWidth("00.0", size))
        kit.text(canvas, name, left, middle, label, kit.condensed, kit.ink)
        drawWheels(canvas, digits, wheels, middle, fitted, Paint.Align.RIGHT)
    }

    fun drawDial(canvas: Canvas, x: Float, y: Float, radius: Float, stat: Stat, history: History) {
        // Network has no fixed maximum, so its dial has no numbers and no redline.
        val scaled = stat != Stat.NETWORK
        val alert = Stats.needsAttention(stat, history.latest)
        drawFace(canvas, x, y, radius, stat, ticks = 50, edge = 5f, major = 2f)
        val numbers = radius * if (radius < 60f) .6f else .65f
        if (scaled) for (i in 0..10 step if (radius < 60f) 2 else 1) {
            val angle = Math.toRadians((START + SWEEP * i / 10).toDouble())
            val red = if (stat == Stat.BATTERY) i <= 1 else i >= 9
            kit.text(
                canvas, "$i", x + cos(angle).toFloat() * numbers, y + sin(angle).toFloat() * numbers,
                maxOf(radius * .175f, 9f), kit.condensed, if (red) kit.warning else kit.ink, Paint.Align.CENTER
            )
        }
        val unit = Stats.measure(stat, history.latest).unit
        // On a small dial a longer name would sit under the needle at low readings.
        val note = if (!scaled) unit else if (radius < 60f) "" else "×10"
        val label = "${kit.name(stat)} $note".trim()
        val wheels = radius * if (radius < 60f) .25f else .3f
        val size = kit.fit(label, maxOf(radius * .16f, 10f), kit.condensed, radius * .48f)
        kit.text(canvas, label, x, y + radius * .37f, size, kit.condensed, kit.ink, Paint.Align.CENTER)
        drawWheels(canvas, digits(stat, history.latest, pad = !scaled), x, y + radius * .62f, wheels, Paint.Align.CENTER)
        // An alert needle always points down, so the space above the hub is free.
        if (alert) kit.warning(canvas, x, y - radius * .3f, size = maxOf(radius * .09f, 5f))
        drawNeedle(canvas, x, y, radius, if (!scaled) .86f else if (radius < 60f) .43f else .53f, history.level(stat), alert)
    }

    /** [named] writes the name on the face, for a dial with no label outside. */
    fun drawSmallDial(
        canvas: Canvas, x: Float, y: Float, radius: Float, stat: Stat, history: History, named: Boolean = false
    ) {
        val alert = Stats.needsAttention(stat, history.latest)
        drawFace(canvas, x, y, radius, stat, ticks = 20, edge = 4f, major = 1.5f)
        val measure = Stats.measure(stat, history.latest)
        val size = if (named) radius * .34f else maxOf(radius * .4f, 11f)
        if (named) {
            val name = measure.unit.ifEmpty { kit.name(stat) }
            kit.text(canvas, name, x, y + radius * .41f, kit.fit(name, radius * .28f, kit.condensed, radius * .42f), kit.condensed, kit.quiet, Paint.Align.CENTER)
        }
        kit.text(
            canvas, measure.number, x, y + radius * if (named) .7f else .68f, size, kit.condensed,
            if (alert) kit.warning else kit.ink, Paint.Align.CENTER
        )
        if (alert) kit.warning(canvas, x, y - radius * .4f, size = 5f)
        drawNeedle(canvas, x, y, radius, .8f, history.level(stat), alert)
    }

    private fun drawFace(canvas: Canvas, x: Float, y: Float, radius: Float, stat: Stat, ticks: Int, edge: Float, major: Float) {
        kit.fill.color = face
        canvas.drawCircle(x, y, radius, kit.fill)
        kit.arc(canvas, x, y, radius, 0f, 360f, major, rim)
        val outer = radius - edge
        val band = radius * .09f
        if (stat == Stat.BATTERY) kit.arc(canvas, x, y, outer - band / 2, START, SWEEP * .15f, band, kit.warning, Paint.Cap.BUTT)
        else if (stat != Stat.NETWORK) kit.arc(canvas, x, y, outer - band / 2, START + SWEEP * .9f, SWEEP * .1f, band, kit.warning, Paint.Cap.BUTT)
        kit.stroke.strokeCap = Paint.Cap.BUTT
        for (i in 0..ticks) {
            val angle = Math.toRadians((START + SWEEP * i / ticks).toDouble())
            val dx = cos(angle).toFloat()
            val dy = sin(angle).toFloat()
            val big = i % 5 == 0
            val inner = outer - radius * if (big) .15f else .08f
            kit.stroke.color = if (big) kit.ink else kit.quiet
            kit.stroke.strokeWidth = if (big) major else 1f
            canvas.drawLine(x + dx * outer, y + dy * outer, x + dx * inner, y + dy * inner, kit.stroke)
        }
    }

    private fun drawNeedle(canvas: Canvas, x: Float, y: Float, radius: Float, reach: Float, level: Float, alert: Boolean) {
        canvas.save()
        canvas.rotate(START + SWEEP * level, x, y)
        kit.fill.color = if (alert) kit.warning else needle
        canvas.drawPath(Path().apply {
            moveTo(x + radius * reach, y)
            lineTo(x, y + radius * .06f)
            lineTo(x - radius * .2f, y)
            lineTo(x, y - radius * .06f)
            close()
        }, kit.fill)
        canvas.restore()
        kit.fill.color = wheel
        canvas.drawCircle(x, y, radius * .11f, kit.fill)
        kit.arc(canvas, x, y, radius * .11f, 0f, 360f, 1f, rim)
    }

    /** The smallest sizes: shift lights over an odometer. */
    private fun drawStrip(canvas: Canvas, width: Float, height: Float, stat: Stat, history: History) {
        val alert = Stats.needsAttention(stat, history.latest)
        val narrow = width < 140f
        val left = 16f
        val right = width - 16f
        val top = height * .25f
        val middle = height * .65f
        val name = kit.name(stat)
        val label = kit.labelSize * 1.1f
        val labelWidth = kit.width(name, label, kit.condensed)
        val labelY = if (narrow) top else middle
        kit.text(canvas, name, left, labelY, label, kit.condensed, kit.ink)
        if (alert) kit.warning(canvas, left + labelWidth + 11f, labelY, size = 6f)

        val unit = kit.text(canvas, "%", right, middle, 16f, kit.condensed, kit.ink, Paint.Align.RIGHT) + 5f
        val taken = if (narrow) 0f else labelWidth + if (alert) 22f else 8f
        val size = minOf(38f, height * .45f)
        val fitted = size * minOf(1f, (right - left - unit - taken) / wheelsWidth("000", size))
        drawWheels(canvas, digits(stat, history.latest), right - unit, middle, fitted, Paint.Align.RIGHT)
        if (narrow) return

        val count = ((right - left) / 13f).roundToInt()
        val lit = (count * history.level(stat)).roundToInt()
        val redline = count - maxOf(1, count / 10)
        for (i in 0 until count) {
            kit.fill.color = if (i >= lit) kit.track else if (i >= redline) kit.warning else needle
            canvas.drawCircle(left + 4f + i * (right - left - 8f) / (count - 1), top, 4f, kit.fill)
        }
    }

    /** The reading without its unit. Padding keeps the number of wheels the same. */
    private fun digits(stat: Stat, value: Float?, pad: Boolean = true): String {
        val number = Stats.measure(stat, value).number.removeSuffix("%")
        return if (!pad || value == null) number else number.padStart(if ('.' in number) 4 else 3, '0')
    }

    fun wheelsWidth(digits: String, size: Float) =
        digits.sumOf { (if (it == '.') size * POINT else size * WHEEL + GAP).toDouble() }.toFloat() - GAP

    /** One wheel per digit. When there is room, the last wheel is white and shows the next digit coming up. */
    fun drawWheels(canvas: Canvas, digits: String, x: Float, middle: Float, size: Float, align: Paint.Align) {
        val total = wheelsWidth(digits, size)
        var left = if (align == Paint.Align.CENTER) x - total / 2 else x - total
        digits.forEachIndexed { i, char ->
            if (char == '.') {
                kit.fill.color = kit.ink
                canvas.drawCircle(left + (size * POINT - GAP) / 2, middle + size * .3f, size * .07f, kit.fill)
                left += size * POINT
                return@forEachIndexed
            }
            val box = RectF(left, middle - size / 2, left + size * WHEEL, middle + size / 2)
            val rolling = size >= 26f && i == digits.lastIndex && char.isDigit()
            canvas.save()
            canvas.clipPath(Path().apply { addRoundRect(box, size * .12f, size * .12f, Path.Direction.CW) })
            canvas.drawColor(if (rolling) WHITE_WHEEL else wheel)
            val ink = if (rolling) WHITE_WHEEL_INK else WHEEL_INK
            fun digit(text: String, y: Float) =
                kit.text(canvas, text, box.centerX(), y, size * .8f, kit.condensed, ink, Paint.Align.CENTER)
            digit("$char", if (rolling) middle - size * .1f else middle)
            if (rolling) digit("${(char.digitToInt() + 1) % 10}", middle + size * .6f)
            if (size >= 26f) {
                // The wheels curve away at the top and bottom.
                kit.fill.color = SHADE
                canvas.drawRect(box.left, box.top, box.right, box.top + size * .08f, kit.fill)
                canvas.drawRect(box.left, box.bottom - size * .1f, box.right, box.bottom, kit.fill)
            }
            canvas.restore()
            left += size * WHEEL + GAP
        }
    }

    private companion object {
        const val START = 135f
        const val SWEEP = 270f
        const val WHEEL = .74f
        const val POINT = .3f
        const val GAP = 1.5f
        const val UNIT = 12f

        // Odometer wheels are the same in light and dark.
        const val WHEEL_INK = 0xFFFFFFFF.toInt()
        const val WHITE_WHEEL = 0xFFF4F4F4.toInt()
        const val WHITE_WHEEL_INK = 0xFF111111.toInt()
        const val SHADE = 0x47000000
    }
}
