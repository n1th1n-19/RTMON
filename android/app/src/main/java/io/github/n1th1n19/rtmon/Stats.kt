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

    fun needsAttention(stat: Stat, value: Float?): Boolean = when {
        value == null -> false
        stat == Stat.CPU || stat == Stat.RAM -> value >= HIGH_LOAD
        stat == Stat.BATTERY -> value <= LOW_BATTERY
        else -> false
    }
}
