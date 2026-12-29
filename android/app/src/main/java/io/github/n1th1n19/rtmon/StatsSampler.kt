package io.github.n1th1n19.rtmon

import android.app.ActivityManager
import android.content.Context
import android.content.SharedPreferences
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.SystemClock
import java.io.File

/**
 * Takes one reading of every stat and keeps the recent history.
 *
 * Counters and history live in SharedPreferences, not in memory, because Android
 * may kill the process between two ticks.
 */
class StatsSampler(private val context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("stats", Context.MODE_PRIVATE)

    /** Reads the stats, unless the last reading is so recent that it can be reused. */
    fun sample(): Map<Stat, History> {
        val now = SystemClock.elapsedRealtime()
        val lastAt = prefs.getLong(KEY_SAMPLED_AT, -1L)
        val elapsed = now - lastAt
        val known = lastAt >= 0L && elapsed >= 0L
        val history = Stat.values().associateWith { History.decode(prefs.getString(historyKey(it), null)) }
        if (known && elapsed < REUSE_MS) return history

        // After a long pause the counters would give an average over the whole pause.
        val comparable = known && elapsed <= STALE_MS
        val editor = prefs.edit().putLong(KEY_SAMPLED_AT, now)
        val reading = mapOf(
            Stat.CPU to cpu(editor, comparable),
            Stat.RAM to ram(),
            Stat.BATTERY to battery(),
            Stat.NETWORK to network(editor, comparable, elapsed),
        )
        val updated = history.mapValues { (stat, old) ->
            (if (comparable) old else old.addGap()).add(reading[stat])
        }
        updated.forEach { (stat, value) -> editor.putString(historyKey(stat), value.encode()) }
        editor.apply()
        return updated
    }

    /**
     * True utilisation where /proc/stat is readable (Android 7 and below, some ROMs).
     * Android 8+ blocks it, so fall back to clock load: current against maximum clock.
     */
    private fun cpu(editor: SharedPreferences.Editor, comparable: Boolean): Float? {
        val current = Stats.parseCpuLine(readFirstLine("/proc/stat")) ?: return clockLoad()
        val previous = CpuTimes(prefs.getLong(KEY_CPU_TOTAL, -1L), prefs.getLong(KEY_CPU_IDLE, -1L))
        editor.putLong(KEY_CPU_TOTAL, current.total).putLong(KEY_CPU_IDLE, current.idle)
        return Stats.cpuPercent(previous.takeIf { comparable && it.total >= 0L }, current)
    }

    private fun clockLoad(): Float? {
        val cores = File("/sys/devices/system/cpu").listFiles { f -> CORE_DIR.matches(f.name) }
        return Stats.clockPercent(cores.orEmpty().mapNotNull { core ->
            val current = readFirstLine("$core/cpufreq/scaling_cur_freq")?.trim()?.toLongOrNull()
            val max = readFirstLine("$core/cpufreq/cpuinfo_max_freq")?.trim()?.toLongOrNull()
            if (current != null && max != null) current to max else null
        })
    }

    private fun ram(): Float? {
        val info = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java).getMemoryInfo(info)
        if (info.totalMem <= 0L) return null
        return (info.totalMem - info.availMem) * 100f / info.totalMem
    }

    private fun battery(): Float? =
        context.getSystemService(BatteryManager::class.java)
            .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            .takeIf { it in 0..100 }?.toFloat()

    /** Download plus upload for the whole device. */
    private fun network(editor: SharedPreferences.Editor, comparable: Boolean, elapsedMs: Long): Float? {
        val received = TrafficStats.getTotalRxBytes()
        val sent = TrafficStats.getTotalTxBytes()
        if (received < 0L || sent < 0L) return null // TrafficStats.UNSUPPORTED
        val previous = prefs.getLong(KEY_NET_BYTES, -1L).takeIf { comparable && it >= 0L }
        editor.putLong(KEY_NET_BYTES, received + sent)
        return Stats.bytesPerSecond(previous, received + sent, elapsedMs)
    }

    private fun readFirstLine(path: String): String? = try {
        File(path).bufferedReader().use { it.readLine() }
    } catch (e: Exception) {
        null
    }

    private fun historyKey(stat: Stat) = "history_${stat.name.lowercase()}"

    companion object {
        /** Readings closer together than this are too noisy, so the last one is shown again. */
        const val REUSE_MS = 2_000L
        const val STALE_MS = 15_000L

        private const val KEY_SAMPLED_AT = "sampled_at"
        private const val KEY_CPU_TOTAL = "cpu_total"
        private const val KEY_CPU_IDLE = "cpu_idle"
        private const val KEY_NET_BYTES = "net_bytes"
        private val CORE_DIR = Regex("cpu\\d+")
    }
}
