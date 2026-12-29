package io.github.n1th1n19.rtmon

import java.util.Locale
import kotlin.math.roundToInt

enum class Stat { CPU, RAM, BATTERY, NETWORK }

/** CPU time counters from /proc/stat, in jiffies. */
data class CpuTimes(val total: Long, val idle: Long)

/** A number and its unit, kept apart because units are not set in the LED font. */
data class Measure(val number: String, val unit: String)

/** Pure calculations: no Android types, so they run in plain unit tests. */
object Stats {
    const val UNKNOWN = "--"
    private const val KB = 1024f

    /** Android delays alarms set closer than this. */
    private const val SOONEST_MS = 5_000L

    // Percent levels that turn a value red.
    private const val HIGH_LOAD = 90f
    private const val LOW_BATTERY = 15f

    /** Parses the aggregate "cpu" line: user nice system idle iowait irq softirq steal. */
    fun parseCpuLine(line: String?): CpuTimes? {
        val fields = line?.trim()?.split(Regex("\\s+")) ?: return null
        val values = fields.drop(1).take(8).mapNotNull { it.toLongOrNull() }
        if (fields[0] != "cpu" || values.size < 8) return null
        return CpuTimes(total = values.sum(), idle = values[3] + values[4])
    }

    /** Busy percent between two readings, or null when they can't be compared. */
    fun cpuPercent(previous: CpuTimes?, current: CpuTimes): Float? {
        if (previous == null) return null
        val total = current.total - previous.total
        val idle = current.idle - previous.idle
        if (total <= 0L || idle !in 0..total) return null
        return (total - idle) * 100f / total
    }

    /** Current clock against maximum clock, summed over (current, max) pairs. */
    fun clockPercent(cores: List<Pair<Long, Long>>): Float? {
        val max = cores.sumOf { it.second }
        if (max <= 0L) return null
        return (cores.sumOf { it.first } * 100f / max).coerceIn(0f, 100f)
    }

    /** Bytes per second, or null when the counter went backwards (reboot) or no time passed. */
    fun bytesPerSecond(previous: Long?, current: Long, elapsedMs: Long): Float? {
        if (previous == null || elapsedMs <= 0L || current < previous) return null
        return (current - previous) * 1000f / elapsedMs
    }

    fun measure(stat: Stat, value: Float?): Measure = when {
        value == null -> Measure(UNKNOWN, "")
        stat == Stat.NETWORK -> speed(value)
        else -> Measure("${value.roundToInt()}%", "")
    }

    // Locale.US throughout: the LED font only has Latin digits.
    private fun speed(bytesPerSecond: Float): Measure {
        val kb = bytesPerSecond / KB
        return when {
            bytesPerSecond < 1000f -> Measure(bytesPerSecond.roundToInt().toString(), "B/s")
            kb < 9.95f -> Measure(String.format(Locale.US, "%.1f", kb), "KB/s")
            kb < 999.5f -> Measure(kb.roundToInt().toString(), "KB/s")
            kb / KB < 99.95f -> Measure(String.format(Locale.US, "%.1f", kb / KB), "MB/s")
            else -> Measure((kb / KB).roundToInt().toString(), "MB/s")
        }
    }

    fun celsius(degrees: Float) = "${degrees.roundToInt()} °C"

    fun volts(volts: Float) = String.format(Locale.US, "%.1f V", volts)

    fun gigahertz(kilohertz: Long) = String.format(Locale.US, "%.1f GHz", kilohertz / 1e6)

    /** Counts in thousands, as Android's storage settings do. */
    fun gigabytes(bytes: Long): String {
        val gb = bytes / 1e9
        return when {
            gb < 9.95 -> String.format(Locale.US, "%.1f GB", gb)
            gb < 999.5 -> "${gb.roundToInt()} GB"
            else -> String.format(Locale.US, "%.1f TB", gb / 1000)
        }
    }

    /** Counts in 1024s, as memory sizes are sold. */
    fun gibibytes(bytes: Long) = String.format(Locale.US, "%.1f GB", bytes / (1024.0 * 1024 * 1024))

    /** The two largest units, such as "3d 14h", "14h 5m" or "5m". */
    fun duration(ms: Long): String {
        val minutes = maxOf(0L, ms) / 60_000
        val hours = minutes / 60
        return when {
            hours >= 24 -> "${hours / 24}d ${hours % 24}h"
            hours > 0 -> "${hours}h ${minutes % 60}m"
            else -> "${minutes}m"
        }
    }

    /** A place in a song, such as "3:05" or "1:02:09". */
    fun playTime(ms: Long): String {
        val seconds = maxOf(0L, ms) / 1000
        val hours = seconds / 3600
        return if (hours > 0) String.format(Locale.US, "%d:%02d:%02d", hours, seconds / 60 % 60, seconds % 60)
        else String.format(Locale.US, "%d:%02d", seconds / 60, seconds % 60)
    }

    /** Six odometer digits. They count megabytes, then gigabytes once those no longer fit. */
    fun odometer(bytes: Long?): Measure {
        val mb = (bytes ?: return Measure("------", "MB")) / 1_000_000
        return if (mb <= 999_999) Measure("$mb".padStart(6, '0'), "MB") else Measure("${mb / 1000}".padStart(6, '0'), "GB")
    }

    /** Time to the next refresh. With a clock on screen, one refresh lands just after each new minute. */
    fun nextRefresh(nowMs: Long, everyMs: Long, clock: Boolean): Long {
        val toMinute = 60_000 - nowMs % 60_000
        return when {
            !clock -> everyMs
            toMinute < SOONEST_MS -> SOONEST_MS
            // Going straight to the minute also avoids a leftover wait that is too short for an alarm.
            toMinute < everyMs + SOONEST_MS -> toMinute + 20
            else -> everyMs
        }
    }

    fun needsAttention(stat: Stat, value: Float?): Boolean = when {
        value == null -> false
        stat == Stat.CPU || stat == Stat.RAM -> value >= HIGH_LOAD
        stat == Stat.BATTERY -> value <= LOW_BATTERY
        else -> false
    }
}
