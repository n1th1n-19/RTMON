package io.github.n1th1n19.rtmon

import android.app.ActivityManager
import android.content.Context
import android.content.SharedPreferences
import android.content.Intent
import android.content.IntentFilter
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import java.io.File
import kotlin.math.roundToInt

/**
 * Takes one reading of every stat and keeps the recent history.
 *
 * Counters and history live in SharedPreferences, not in memory, because Android
 * may kill the process between two ticks.
 */
class StatsSampler private constructor(
    private val context: Context, store: String, private val reuseMs: Long, private val staleMs: Long
) {
    /** For the widgets. */
    constructor(context: Context) : this(
        context, "stats", REUSE_MS, staleMs = Settings(context).refreshSeconds * 3_000L
    )

    private val prefs: SharedPreferences = context.getSharedPreferences(store, Context.MODE_PRIVATE)

    /** Reads the stats, unless the last reading is so recent that it can be reused. */
    fun sample(): Map<Stat, History> {
        val now = SystemClock.elapsedRealtime()
        val lastAt = prefs.getLong(KEY_SAMPLED_AT, -1L)
        val elapsed = now - lastAt
        val known = lastAt >= 0L && elapsed >= 0L
        val history = Stat.values().associateWith { History.decode(prefs.getString(historyKey(it), null)) }
        if (known && elapsed < reuseMs) return history

        // After a long pause the counters would give an average over the whole pause.
        val comparable = known && elapsed <= staleMs
        val editor = prefs.edit().putLong(KEY_SAMPLED_AT, now)
        val (down, up) = traffic(editor, comparable, elapsed)
        val reading = mapOf(
            Stat.CPU to cpu(editor, comparable),
            Stat.RAM to ram(),
            Stat.BATTERY to battery(),
            Stat.NETWORK to if (down == null || up == null) null else down + up,
        )
        val updated = history.mapValues { (stat, old) ->
            (if (comparable) old else old.addGap()).add(reading[stat])
        }
        updated.forEach { (stat, value) -> editor.putString(historyKey(stat), value.encode()) }
        fun extend(key: String, value: Float?, size: Int) {
            val old = History.decode(prefs.getString(key, null), size)
            editor.putString(key, (if (comparable) old else old.addGap()).add(value, size).encode())
        }
        extend(KEY_DOWNLOAD, down, History.SIZE)
        extend(KEY_UPLOAD, up, History.SIZE)
        // Whole numbers are enough for a heatmap, and keep the longer lists short.
        TRAILS.forEach { extend(trailKey(it), reading[it]?.roundToInt()?.toFloat(), History.TRAIL) }
        editor.apply()
        return updated
    }

    /** What the extra widgets show on top of [history], the result of [sample]. */
    fun readings(history: Map<Stat, History>) = Readings(
        history = history,
        download = History.decode(prefs.getString(KEY_DOWNLOAD, null)),
        upload = History.decode(prefs.getString(KEY_UPLOAD, null)),
        trails = TRAILS.associateWith { History.decode(prefs.getString(trailKey(it), null), History.TRAIL) },
        battery = batteryDetails(),
        storage = storage(),
        cores = cores(),
        uptimeMs = SystemClock.elapsedRealtime(),
        dataBytes = bytes()?.let { (received, sent) -> received + sent },
        timeMs = System.currentTimeMillis(),
        memory = memory()?.let { Memory(it.totalMem - it.availMem, it.totalMem) },
        trueCpu = Stats.parseCpuLine(readFirstLine("/proc/stat")) != null,
    )

    private fun batteryDetails(): BatteryDetails? {
        // Android keeps the last battery broadcast, so asking for it needs no receiver.
        val state = context.applicationContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
        val plugged = state.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val power = when (state.getIntExtra(BatteryManager.EXTRA_STATUS, -1)) {
            BatteryManager.BATTERY_STATUS_CHARGING -> Power.CHARGING
            BatteryManager.BATTERY_STATUS_FULL -> Power.FULL
            else -> if (plugged != 0) Power.PLUGGED_IN else Power.ON_BATTERY
        }
        val left = if (power == Power.CHARGING && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            context.getSystemService(BatteryManager::class.java).computeChargeTimeRemaining()
        } else -1L
        return BatteryDetails(
            power,
            celsius = state.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0).takeIf { it != 0 }?.let { it / 10f },
            // Millivolts, though a few phones report whole volts.
            volts = state.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0).takeIf { it > 0 }?.let { if (it > 100) it / 1000f else it.toFloat() },
            fullInMs = left.takeIf { it > 0L },
            source = when (plugged) {
                0 -> R.string.source_battery
                BatteryManager.BATTERY_PLUGGED_AC -> R.string.source_charger
                BatteryManager.BATTERY_PLUGGED_USB -> R.string.source_usb
                BatteryManager.BATTERY_PLUGGED_WIRELESS -> R.string.source_wireless
                else -> null
            },
            health = when (state.getIntExtra(BatteryManager.EXTRA_HEALTH, 0)) {
                BatteryManager.BATTERY_HEALTH_GOOD -> R.string.health_good
                BatteryManager.BATTERY_HEALTH_OVERHEAT -> R.string.health_hot
                BatteryManager.BATTERY_HEALTH_COLD -> R.string.health_cold
                BatteryManager.BATTERY_HEALTH_DEAD -> R.string.health_dead
                BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> R.string.health_voltage
                BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> R.string.health_failing
                else -> null
            },
        )
    }

    private fun storage(): Storage? = try {
        val data = StatFs(Environment.getDataDirectory().path)
        Storage(data.totalBytes, data.availableBytes).takeIf { it.totalBytes > 0L }
    } catch (e: IllegalArgumentException) {
        null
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

    private fun clockLoad(): Float? =
        Stats.clockPercent(cores().mapNotNull { core -> core.current?.let { it to core.max } })

    private fun cores(): List<Core> = File("/sys/devices/system/cpu").listFiles { f -> CORE_DIR.matches(f.name) }.orEmpty()
        .sortedBy { it.name.removePrefix("cpu").toInt() }
        .mapNotNull { core ->
            val max = readFirstLine("$core/cpufreq/cpuinfo_max_freq")?.trim()?.toLongOrNull()?.takeIf { it > 0L }
            max?.let { Core(readFirstLine("$core/cpufreq/scaling_cur_freq")?.trim()?.toLongOrNull(), it) }
        }

    private fun ram(): Float? {
        val info = memory() ?: return null
        return (info.totalMem - info.availMem) * 100f / info.totalMem
    }

    private fun memory(): ActivityManager.MemoryInfo? = ActivityManager.MemoryInfo()
        .also { context.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
        .takeIf { it.totalMem > 0L }

    private fun battery(): Float? =
        context.getSystemService(BatteryManager::class.java)
            .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            .takeIf { it in 0..100 }?.toFloat()

    /** Bytes received and sent by the whole device since it started. */
    private fun bytes(): Pair<Long, Long>? {
        val received = TrafficStats.getTotalRxBytes()
        val sent = TrafficStats.getTotalTxBytes()
        return if (received < 0L || sent < 0L) null else received to sent // TrafficStats.UNSUPPORTED
    }

    /** Download and upload speed. */
    private fun traffic(editor: SharedPreferences.Editor, comparable: Boolean, elapsedMs: Long): Pair<Float?, Float?> {
        val (received, sent) = bytes() ?: return null to null
        fun speed(key: String, now: Long): Float? {
            val previous = prefs.getLong(key, -1L).takeIf { comparable && it >= 0L }
            editor.putLong(key, now)
            return Stats.bytesPerSecond(previous, now, elapsedMs)
        }
        return speed(KEY_RECEIVED, received) to speed(KEY_SENT, sent)
    }

    private fun readFirstLine(path: String): String? = try {
        File(path).bufferedReader().use { it.readLine() }
    } catch (e: Exception) {
        null
    }

    private fun historyKey(stat: Stat) = "history_${stat.name.lowercase()}"
    private fun trailKey(stat: Stat) = "trail_${stat.name.lowercase()}"

    companion object {
        /** Readings closer together than this are too noisy, so the last one is shown again. */
        const val REUSE_MS = 2_000L

        /** How often the app's own screens update. */
        const val LIVE_MS = 2_000L

        /** For the app, with a history of its own. */
        fun live(context: Context) = StatsSampler(context, "live", reuseMs = LIVE_MS / 2, staleMs = LIVE_MS * 3)

        private const val KEY_SAMPLED_AT = "sampled_at"
        private const val KEY_CPU_TOTAL = "cpu_total"
        private const val KEY_CPU_IDLE = "cpu_idle"
        private const val KEY_RECEIVED = "net_received"
        private const val KEY_SENT = "net_sent"
        private const val KEY_DOWNLOAD = "history_download"
        private const val KEY_UPLOAD = "history_upload"
        private val TRAILS = listOf(Stat.CPU, Stat.NETWORK)
        private val CORE_DIR = Regex("cpu\\d+")
    }
}
