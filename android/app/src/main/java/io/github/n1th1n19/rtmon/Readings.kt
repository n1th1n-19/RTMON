package io.github.n1th1n19.rtmon

enum class Power { CHARGING, FULL, PLUGGED_IN, ON_BATTERY }

/** [fullInMs] is null when the phone gives no estimate. */
data class BatteryDetails(
    val power: Power, val celsius: Float?, val volts: Float?, val fullInMs: Long? = null,
    /** Names to show, as string resources. */
    val source: Int? = null, val health: Int? = null,
) {
    val hot get() = celsius != null && celsius >= HOT

    private companion object {
        const val HOT = 45f
    }
}

data class Memory(val usedBytes: Long, val totalBytes: Long)

data class Storage(val totalBytes: Long, val freeBytes: Long) {
    val usedPercent get() = if (totalBytes > 0L) (totalBytes - freeBytes) * 100f / totalBytes else 0f
    val nearlyFull get() = usedPercent >= NEARLY_FULL

    private companion object {
        const val NEARLY_FULL = 95f
    }
}

/** Clock speeds in kHz. [current] is null while the phone has the core switched off. */
data class Core(val current: Long?, val max: Long)

/** Everything the app and the extra widgets show. A null means the phone doesn't say. */
data class Readings(
    val history: Map<Stat, History>,
    val download: History,
    val upload: History,
    /** Longer histories for the heatmaps. */
    val trails: Map<Stat, History>,
    val battery: BatteryDetails?,
    val storage: Storage?,
    val cores: List<Core>,
    val uptimeMs: Long,
    val dataBytes: Long?,
    val timeMs: Long,
    val memory: Memory? = null,
    /** False when CPU is clock load, because the phone hides its real use. */
    val trueCpu: Boolean = false,
    /** Only read when something shows it. */
    val song: Song = Song(),
) {
    fun of(stat: Stat) = history[stat] ?: History()

    companion object {
        /** For the now-playing widgets, which need nothing else. */
        fun of(song: Song) =
            Readings(emptyMap(), History(), History(), emptyMap(), null, null, emptyList(), 0L, null, 0L, song = song)
    }
}
