package io.github.n1th1n19.rtmon

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.format.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Draws the extra widgets.
 *
 * Each has a smallest size it is designed for. Below that it shrinks as a whole, and
 * above that the spare room goes to its graph or its margins.
 */
class PanelDesign(private val context: Context, private val kit: DrawKit) {

    private val race by lazy { RaceDesign(kit) }
    private val cluster by lazy { ClusterDesign(kit) }
    private val label = kit.labelSize

    fun draw(canvas: Canvas, width: Float, height: Float, panel: Panel, readings: Readings) {
        kit.surface = kit.color(panel.backgroundColor)
        if (panel.background == 0) {
            val radius = minOf(width, height) / 2
            canvas.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, width, height), radius, radius, Path.Direction.CW) })
            canvas.drawColor(kit.surface)
        }
        val (minWidth, minHeight) = when (panel.shape) {
            PanelShape.SMALL -> 150f to 68f
            PanelShape.STRIP -> 290f to 68f
            PanelShape.SQUARE -> 145f to 145f
            else -> 290f to 145f
        }
        val scale = minOf(width / minWidth, height / minHeight).coerceAtMost(MAX_SCALE).let { if (it < 1f) it else maxOf(1f, it * .8f) }
        canvas.scale(scale, scale)
        val w = width / scale
        val h = height / scale
        when (panel) {
            Panel.BATTERY -> drawBattery(canvas, w, h, readings)
            Panel.STORAGE -> drawStorage(canvas, w, h, readings.storage)
            Panel.UPTIME -> drawUptime(canvas, w, h, readings.uptimeMs)
            Panel.PILL_CPU, Panel.PILL_RAM, Panel.PILL_BATTERY, Panel.PILL_NETWORK ->
                drawPill(canvas, w, h, panel.stat!!, readings.of(panel.stat))
            Panel.NETWORK -> drawNetwork(canvas, w, h, readings)
            Panel.CIRCLE_ROW -> RingsDesign(kit).drawRow(canvas, w, h, readings.history)
            Panel.HEATMAP_CPU, Panel.HEATMAP_NETWORK -> drawHeatmap(canvas, w, h, panel.stat!!, readings)
            Panel.ODOMETER -> drawOdometer(canvas, w, h, readings.dataBytes)
            Panel.CHARGE_BAR -> drawChargeBar(canvas, w, h, readings)
            Panel.TRIPLE_RINGS -> drawTripleRings(canvas, w, h, readings)
            Panel.CORES -> drawCores(canvas, w, h, readings.cores)
            Panel.CLOCK -> drawClock(canvas, w, h, readings)
            else -> Unit // PlayerDesign draws the now-playing widgets.
        }
    }

    private fun drawBattery(canvas: Canvas, w: Float, h: Float, readings: Readings) {
        val value = readings.of(Stat.BATTERY).latest
        val low = Stats.needsAttention(Stat.BATTERY, value)
        val details = readings.battery
        val hot = details?.hot == true
        val m = h / 2
        val right = w - 16f
        kit.text(canvas, Stats.measure(Stat.BATTERY, value).number, 16f, m - 7f, 28f, kit.led, if (low) kit.warning else kit.ink)
        if (details == null) return
        val status = powerName(context, details.power)
        kit.text(canvas, status, 16f, m + 20f, kit.fit(status, label, kit.medium, w - 60f), kit.medium, kit.quiet)
        details.celsius?.let {
            kit.text(canvas, Stats.celsius(it), right, m - 14f, 13f, kit.medium, if (hot) kit.warning else kit.ink, Paint.Align.RIGHT)
        }
        details.volts?.let { kit.text(canvas, Stats.volts(it), right, m + 3f, 13f, kit.medium, kit.ink, Paint.Align.RIGHT) }
        if (low || hot) kit.warning(canvas, right - 8f, m + 20f)
        else if (details.power == Power.CHARGING) drawBolt(canvas, right - 7f, m + 21f)
    }

    private fun drawBolt(canvas: Canvas, x: Float, y: Float) {
        kit.fill.color = kit.accent(Stat.BATTERY)
        canvas.drawPath(Path().apply {
            moveTo(x + 1.5f, y - 8f)
            lineTo(x - 5.5f, y + 1f)
            lineTo(x - .5f, y + 1f)
            lineTo(x - 2.5f, y + 8f)
            lineTo(x + 5.5f, y - 2f)
            lineTo(x + .5f, y - 2f)
            close()
        }, kit.fill)
    }

    private fun drawStorage(canvas: Canvas, w: Float, h: Float, storage: Storage?) {
        val m = h / 2
        val right = w - 16f
        val alert = storage?.nearlyFull == true
        val percent = if (storage == null) Stats.UNKNOWN else "${storage.usedPercent.toInt()}%"
        val taken = kit.text(canvas, percent, right, m - 16f, label, kit.bold, if (alert) kit.warning else kit.ink, Paint.Align.RIGHT)
        if (alert) kit.warning(canvas, right - taken - 10f, m - 16f, size = 5.5f)
        val name = context.getString(R.string.panel_storage)
        kit.text(canvas, name, 16f, m - 16f, kit.fit(name, label, kit.medium, w - 54f - taken), kit.medium, kit.quiet)
        val free = if (storage == null) context.getString(R.string.spoken_unknown)
        else context.getString(R.string.storage_free, Stats.gigabytes(storage.freeBytes))
        kit.text(canvas, free, 16f, m + 2f, kit.fit(free, 15f, kit.bold, w - 32f), kit.bold, kit.ink)
        drawBar(canvas, 16f, m + 17f, w - 32f, 7f, (storage?.usedPercent ?: 0f) / 100f, if (alert) kit.warning else kit.ink)
    }

    private fun drawBar(canvas: Canvas, x: Float, y: Float, width: Float, height: Float, level: Float, color: Int) {
        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(RectF(x, y, x + width, y + height), height / 2, height / 2, Path.Direction.CW) })
        canvas.drawColor(kit.track)
        kit.fill.color = color
        canvas.drawRoundRect(x - height, y, x + width * level.coerceIn(0f, 1f), y + height, height / 2, height / 2, kit.fill)
        canvas.restore()
    }

    private fun drawUptime(canvas: Canvas, w: Float, h: Float, uptimeMs: Long) {
        val m = h / 2
        val time = Stats.duration(uptimeMs)
        kit.text(canvas, context.getString(R.string.uptime_label), 16f, m - 15f, label, kit.medium, kit.quiet)
        kit.text(canvas, time, 15f, m + 9f, kit.fit(time, 28f, kit.led, w - 30f), kit.led, kit.ink)
    }

    private fun drawPill(canvas: Canvas, w: Float, h: Float, stat: Stat, history: History) {
        val m = h / 2
        val measure = Stats.measure(stat, history.latest)
        val alert = Stats.needsAttention(stat, history.latest)
        kit.fill.color = if (alert) kit.warning else kit.accent(stat)
        kit.fill.alpha = 87
        canvas.drawRect(0f, 0f, w * history.level(stat), h, kit.fill)
        val name = kit.text(canvas, "${kit.name(stat)} ${measure.unit}".trim(), 24f, m - 13f, label * 1.08f, kit.medium, kit.ink)
        // Red on red would be hard to read, so only the triangle and the fill change.
        if (alert) kit.warning(canvas, 24f + name + 13f, m - 13f, kit.ink, size = 6f)
        kit.text(canvas, measure.number, 23f, m + 11f, 26f, kit.led, kit.ink)
    }

    private fun drawNetwork(canvas: Canvas, w: Float, h: Float, readings: Readings) {
        val m = h / 2
        val down = kit.accent(Stat.NETWORK)
        val up = kit.accent(Stat.BATTERY)
        listOf(readings.download.latest to -1, readings.upload.latest to 1).forEach { (value, side) ->
            val y = m + side * 12.5f
            val measure = Stats.measure(Stat.NETWORK, value)
            drawArrow(canvas, 22f, y, if (side < 0) 1f else -1f, if (side < 0) down else up)
            kit.text(canvas, "${measure.number} ${measure.unit}".trim(), 34f, y, 15f, kit.bold, kit.ink)
        }
        // One scale for both lines, so they can be compared.
        val max = maxOf(readings.download.scale(NETWORK_FLOOR), readings.upload.scale(NETWORK_FLOOR))
        val area = RectF(122f, 14f, w - 16f, h - 14f)
        kit.graph(canvas, area, Stat.NETWORK, readings.download, down, 2f, shade = 36, max = max)
        kit.graph(canvas, area, Stat.NETWORK, readings.upload, up, 2f, shade = 0, max = max)
    }

    /** [way] is 1 for down and -1 for up. */
    private fun drawArrow(canvas: Canvas, x: Float, y: Float, way: Float, color: Int) {
        kit.stroke.color = color
        kit.stroke.strokeWidth = 2f
        kit.stroke.strokeCap = Paint.Cap.ROUND
        canvas.drawPath(Path().apply {
            moveTo(x, y - 5f * way)
            lineTo(x, y + 5f * way)
            moveTo(x - 4f, y + way)
            lineTo(x, y + 5f * way)
            lineTo(x + 4f, y + way)
        }, kit.stroke)
    }

    /** Each dot is one reading, oldest at the top left and newest at the bottom right. */
    private fun drawHeatmap(canvas: Canvas, w: Float, h: Float, stat: Stat, readings: Readings) {
        val m = h / 2
        val history = readings.of(stat)
        val measure = Stats.measure(stat, history.latest)
        val alert = Stats.needsAttention(stat, history.latest)
        val name = kit.text(canvas, measure.unit.ifEmpty { kit.name(stat) }, 16f, m - 15f, label, kit.medium, kit.quiet)
        if (alert) kit.warning(canvas, 16f + name + 11f, m - 15f, size = 5.5f)
        val number = measure.number
        kit.text(canvas, number, 15f, m + 8f, kit.fit(number, 24f, kit.led, 58f), kit.led, if (alert) kit.warning else kit.ink)

        val trail = readings.trails[stat] ?: History()
        val max = if (stat == Stat.NETWORK) trail.scale(NETWORK_FLOOR) else 100f
        val columns = History.TRAIL / HEAT_ROWS
        val step = minOf((w - 80f - 16f) / columns, (h - 18f) / HEAT_ROWS)
        val left = w - 16f - columns * step
        val top = m - HEAT_ROWS * step / 2
        val empty = History.TRAIL - trail.points.size
        kit.stroke.strokeCap = Paint.Cap.ROUND
        for (i in 0 until History.TRAIL) {
            val value = trail.points.getOrNull(i - empty)
            if (value == null) {
                kit.stroke.color = kit.color(R.color.widget_dot_off)
                kit.stroke.strokeWidth = step * .3f
            } else {
                kit.stroke.color = kit.accent(stat)
                kit.stroke.alpha = HEAT[(value / max * HEAT.size).toInt().coerceIn(HEAT.indices)]
                kit.stroke.strokeWidth = step * .76f
            }
            canvas.drawPoint(left + (i / HEAT_ROWS + .5f) * step, top + (i % HEAT_ROWS + .5f) * step, kit.stroke)
        }
        kit.stroke.alpha = 255
    }

    private fun drawOdometer(canvas: Canvas, w: Float, h: Float, bytes: Long?) {
        val m = h / 2
        val total = Stats.odometer(bytes)
        val unit = 16f + kit.width("MB", 16f, kit.condensed) + 7f
        kit.text(canvas, total.unit, w - 16f, m, 16f, kit.condensed, kit.ink, Paint.Align.RIGHT)
        val name = context.getString(R.string.odometer_label)
        val since = context.getString(R.string.odometer_since)
        val room = 78f
        kit.text(canvas, name, 18f, m - 9f, kit.fit(name, label * 1.2f, kit.condensed, room), kit.condensed, kit.ink)
        kit.text(canvas, since, 18f, m + 10f, kit.fit(since, label * 1.1f, kit.condensed, room), kit.condensed, kit.quiet)
        val size = minOf(h * .56f, 44f)
        val fitted = size * minOf(1f, (w - 18f - room - 8f - unit) / race.wheelsWidth(total.number, size))
        race.drawWheels(canvas, total.number, w - unit, m, fitted, Paint.Align.RIGHT)
    }

    private fun drawChargeBar(canvas: Canvas, w: Float, h: Float, readings: Readings) {
        val m = h / 2
        val history = readings.of(Stat.BATTERY)
        val measure = Stats.measure(Stat.BATTERY, history.latest)
        val low = Stats.needsAttention(Stat.BATTERY, history.latest)
        val hot = readings.battery?.hot == true
        val left = 100f
        val right = w - 18f
        val number = measure.number.removeSuffix("%")
        val size = kit.fit("100", 27f, kit.wide, 54f)
        val end = 18f + kit.text(canvas, number, 18f, m - 9f, size, kit.wide, if (low) kit.warning else kit.ink)
        kit.text(canvas, kit.unit(measure), end + 4f, m - 6f, 14f, kit.medium, kit.quiet)
        cluster.drawSegments(canvas, left, right, m - 18f, 18f, 10.5f, Stat.BATTERY, history.level(Stat.BATTERY), low)
        val details = readings.battery ?: return
        val status = powerName(context, details.power)
        val room = left - 18f - 8f - if (low) 16f else 0f
        val told = kit.text(canvas, status, 18f, m + 16f, kit.fit(status, label * 1.1f, kit.medium, room), kit.medium, kit.quiet)
        if (low) kit.warning(canvas, 18f + told + 10f, m + 16f, size = 5.5f)

        var from = left
        details.celsius?.let {
            from += kit.text(canvas, Stats.celsius(it), left, m + 16f, label, kit.medium, if (hot) kit.warning else kit.quiet)
            if (hot) {
                kit.warning(canvas, from + 10f, m + 16f, size = 5.5f)
                from += 18f
            }
        }
        val full = details.fullInMs?.let { context.getString(R.string.charge_full_in, Stats.duration(it)) }.orEmpty()
        val until = right - kit.text(canvas, full, right, m + 16f, kit.fit(full, label, kit.medium, right - from - 8f), kit.medium, kit.quiet, Paint.Align.RIGHT)
        val volts = details.volts?.let(Stats::volts) ?: return
        val align = if (full.isEmpty()) Paint.Align.RIGHT else Paint.Align.CENTER
        if (until - from >= kit.width(volts, label, kit.medium) + 16f) {
            kit.text(canvas, volts, if (full.isEmpty()) right else (from + until) / 2, m + 16f, label, kit.medium, kit.quiet, align)
        }
    }

    private fun drawTripleRings(canvas: Canvas, w: Float, h: Float, readings: Readings) {
        val stats = listOf(Stat.CPU, Stat.RAM, Stat.BATTERY)
        val beside = w >= h * 1.15f
        val legend = 40f
        val outer = if (beside) minOf(h / 2 - 14f, (w - 90f) / 2) else minOf(w / 2 - 14f, (h - 16f - legend - 8f) / 2)
        val x = if (beside) (w - 62f) / 2 - 2f else w / 2
        val y = if (beside) h / 2 else (h - legend) / 2
        val thickness = outer * .21f
        stats.forEachIndexed { i, stat ->
            val history = readings.of(stat)
            val alert = Stats.needsAttention(stat, history.latest)
            val color = if (alert) kit.warning else kit.accent(stat)
            val radius = outer - thickness / 2 - i * thickness * 1.36f
            kit.arc(canvas, x, y, radius, 0f, 360f, thickness, kit.track)
            kit.arc(canvas, x, y, radius, -90f, 360f * history.level(stat), thickness, color)

            // The legend runs from the outer ring to the inner one.
            val name = kit.name(stat)
            val size = kit.fit(name, label, kit.medium, 30f)
            val nameWidth = kit.width(name, size, kit.medium)
            val textX = if (beside) w - 58f else w * (.5f + (i - 1) * .3f) - (nameWidth + 11f) / 2
            val textY = if (beside) y + (i - 1) * minOf(42f, h * .27f) - 8f else h - legend + 5f
            if (alert) kit.warning(canvas, textX + 4f, textY, size = 5f)
            else {
                kit.fill.color = color
                canvas.drawCircle(textX + 4f, textY, 4f, kit.fill)
            }
            kit.text(canvas, name, textX + 11f, textY, size, kit.medium, kit.quiet)
            val number = Stats.measure(stat, history.latest).number
            val ink = if (alert) kit.warning else kit.ink
            if (beside) kit.text(canvas, number, textX, textY + 17f, 16f, kit.bold, ink)
            else kit.text(canvas, number, w * (.5f + (i - 1) * .3f), textY + 17f, 15f, kit.bold, ink, Paint.Align.CENTER)
        }
    }

    private fun drawCores(canvas: Canvas, w: Float, h: Float, cores: List<Core>) {
        val right = w - 16f
        val title = context.getString(R.string.panel_cores)
        kit.text(canvas, title, 16f, 24f, kit.fit(title, label * 1.08f, kit.medium, w - 56f), kit.medium, kit.ink)
        if (cores.isEmpty()) {
            kit.text(canvas, context.getString(R.string.spoken_unknown), 16f, h / 2, label, kit.medium, kit.quiet)
            return
        }
        kit.text(canvas, "${cores.size}", right, 24f, label * 1.08f, kit.medium, kit.quiet, Paint.Align.RIGHT)
        val step = (w - 32f) / cores.size
        val bar = minOf(step * .68f, 22f)
        val top = 40f
        val bottom = h - 34f
        cores.forEachIndexed { i, core ->
            val x = 16f + (i + .5f) * step - bar / 2
            kit.fill.color = kit.track
            canvas.drawRoundRect(x, top, x + bar, bottom, bar / 2, bar / 2, kit.fill)
            val level = (core.current ?: return@forEachIndexed).toFloat() / core.max
            val filled = maxOf(bar, (bottom - top) * level.coerceIn(0f, 1f))
            kit.fill.color = kit.accent(Stat.CPU)
            canvas.drawRoundRect(x, bottom - filled, x + bar, bottom, bar / 2, bar / 2, kit.fill)
        }
        val fastest = cores.mapNotNull { it.current }.maxOrNull() ?: return
        val note = context.getString(R.string.cores_fastest, Stats.gigahertz(fastest))
        kit.text(canvas, note, 16f, h - 19f, kit.fit(note, label, kit.medium, w - 32f), kit.medium, kit.quiet)
    }

    private fun drawClock(canvas: Canvas, w: Float, h: Float, readings: Readings) {
        val now = Date(readings.timeMs)
        val hours24 = DateFormat.is24HourFormat(context)
        val middle = (h - 66f) / 2 + 2f
        // Locale.US: the LED font only has Latin digits.
        val time = SimpleDateFormat(if (hours24) "HH:mm" else "h:mm", Locale.US).format(now)
        val size = kit.fit("00:00", minOf(64f, (h - 66f) * .72f), kit.led, w * .6f)
        kit.text(canvas, time, 17f, middle, size, kit.led, kit.ink)

        val locale = context.resources.configuration.locales()
        fun date(skeleton: String) = SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale).format(now)
        val day = date("EEEd")
        val lines = mutableListOf(date("MMMM"))
        if (!hours24) lines += SimpleDateFormat("a", locale).format(now)
        val room = w * .3f
        var y = middle - if (hours24) 10f else 20f
        kit.text(canvas, day, w - 18f, y, kit.fit(day, 18f, kit.bold, room), kit.bold, kit.ink, Paint.Align.RIGHT)
        for (line in lines) {
            y += 20f
            kit.text(canvas, line, w - 18f, y, kit.fit(line, 14f, kit.medium, room), kit.medium, kit.quiet, Paint.Align.RIGHT)
        }

        val cell = (w - 40f + 12f) / 4
        Stat.values().forEachIndexed { i, stat ->
            val history = readings.of(stat)
            val measure = Stats.measure(stat, history.latest)
            val alert = Stats.needsAttention(stat, history.latest)
            val x = 20f + i * cell
            val name = measure.unit.ifEmpty { kit.name(stat) }
            val width = kit.text(canvas, name, x, h - 56f, kit.fit(name, label, kit.medium, cell - 28f), kit.medium, kit.quiet)
            if (alert) kit.warning(canvas, x + width + 10f, h - 56f, size = 5f)
            kit.text(canvas, measure.number, x, h - 37f, kit.fit(measure.number, 18f, kit.bold, cell - 12f), kit.bold, if (alert) kit.warning else kit.ink)
            drawBar(canvas, x, h - 23f, cell - 12f, 4f, history.level(stat), if (alert) kit.warning else kit.accent(stat))
        }
    }

    private companion object {
        /** Beyond this, bigger widgets get more room instead of bigger text. */
        const val MAX_SCALE = 2.4f
        const val HEAT_ROWS = 6

        /** Opacity of a heatmap dot, from quiet to busy. */
        val HEAT = intArrayOf(46, 102, 178, 255)
    }
}

fun powerName(context: Context, power: Power): String = context.getString(
    when (power) {
        Power.CHARGING -> R.string.power_charging
        Power.FULL -> R.string.power_full
        Power.PLUGGED_IN -> R.string.power_plugged_in
        Power.ON_BATTERY -> R.string.power_on_battery
    }
)

/** What a screen reader says for an extra widget. */
fun describePanel(context: Context, panel: Panel, readings: Readings): String {
    fun stats(vararg stats: Stat) = SystemStatsWidget.describe(context, readings.history, stats.toList())
    fun warn(needed: Boolean) = if (needed) " " + context.getString(R.string.spoken_warning) else ""
    val unknown = context.getString(R.string.spoken_unknown)
    return when (panel) {
        Panel.BATTERY, Panel.CHARGE_BAR -> listOfNotNull(
            stats(Stat.BATTERY),
            readings.battery?.let { powerName(context, it.power) },
            readings.battery?.celsius?.let { Stats.celsius(it) + warn(readings.battery.hot) },
            readings.battery?.volts?.let(Stats::volts),
            readings.battery?.fullInMs?.takeIf { panel == Panel.CHARGE_BAR }
                ?.let { context.getString(R.string.charge_full_in, Stats.duration(it)) },
        ).joinToString(", ")
        Panel.STORAGE -> context.getString(R.string.panel_storage) + " " + (readings.storage?.let {
            context.getString(R.string.spoken_percent, "${it.usedPercent.toInt()}") + ", " +
                context.getString(R.string.storage_free, Stats.gigabytes(it.freeBytes)) + warn(it.nearlyFull)
        } ?: unknown)
        Panel.UPTIME -> context.getString(R.string.uptime_label) + " " + Stats.duration(readings.uptimeMs)
        Panel.NETWORK -> context.getString(
            R.string.spoken_down_up,
            SystemStatsWidget.speed(context, readings.download.latest), SystemStatsWidget.speed(context, readings.upload.latest)
        )
        Panel.ODOMETER -> {
            val total = Stats.odometer(readings.dataBytes)
            val amount = if (readings.dataBytes == null) unknown else "${total.number.trimStart('0').ifEmpty { "0" }} ${total.unit}"
            "${context.getString(R.string.odometer_label)} ${context.getString(R.string.odometer_since)} $amount"
        }
        Panel.CORES -> context.getString(R.string.panel_cores) + ": " + (readings.cores.mapNotNull { it.current }.maxOrNull()
            ?.let { "${readings.cores.size}, " + context.getString(R.string.cores_fastest, Stats.gigahertz(it)) } ?: unknown)
        Panel.TRIPLE_RINGS -> stats(Stat.CPU, Stat.RAM, Stat.BATTERY)
        Panel.CIRCLE_ROW -> stats(*Stat.values())
        Panel.CLOCK -> DateFormat.getTimeFormat(context).format(Date(readings.timeMs)) + ", " +
            DateFormat.getLongDateFormat(context).format(Date(readings.timeMs)) + ", " + stats(*Stat.values())
        else -> if (panel.shape.isPlayer) describeSong(context, readings.song) else stats(panel.stat!!)
    }
}

private fun describeSong(context: Context, song: Song): String = when {
    !song.allowed -> context.getString(R.string.player_title) + ". " + context.getString(R.string.player_allow)
    song.title == null -> context.getString(R.string.player_nothing)
    else -> listOfNotNull(
        song.title, song.artist, context.getString(if (song.playing) R.string.player_playing else R.string.player_paused)
    ).joinToString(", ")
}

private fun android.content.res.Configuration.locales(): Locale =
    if (android.os.Build.VERSION.SDK_INT >= 24) locales[0] else @Suppress("DEPRECATION") locale
