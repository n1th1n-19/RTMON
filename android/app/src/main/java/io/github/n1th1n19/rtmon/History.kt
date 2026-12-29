package io.github.n1th1n19.rtmon

/** Rolling window of readings, oldest first. A null is a gap: nothing was measured then. */
data class History(val points: List<Float?> = emptyList()) {

    val latest: Float? get() = points.lastOrNull()

    fun add(value: Float?, size: Int = SIZE) = History((points + value).takeLast(size))

    /** Marks a pause (screen off, app stopped) so the graph shows a break, not a false line. */
    fun addGap() = if (latest == null) this else add(null)

    /** Largest reading in the window, but at least [floor] so quiet noise doesn't fill the graph. */
    fun scale(floor: Float) = maxOf(floor, points.filterNotNull().maxOrNull() ?: 0f)

    /** Unbroken runs as (slot, value) pairs. The newest reading always sits in slot SIZE - 1. */
    fun runs(): List<List<Pair<Int, Float>>> {
        val offset = SIZE - points.size
        val runs = mutableListOf<MutableList<Pair<Int, Float>>>()
        var open = false
        points.forEachIndexed { i, value ->
            if (value == null) {
                open = false
            } else {
                if (!open) runs.add(mutableListOf())
                runs.last().add(offset + i to value)
                open = true
            }
        }
        return runs
    }

    fun encode(): String = points.joinToString(",") { it?.toString() ?: GAP }

    companion object {
        const val SIZE = 20

        /** Readings in a heatmap: 13 minutes at one every 5 seconds. */
        const val TRAIL = 156
        private const val GAP = "-"

        fun decode(text: String?, size: Int = SIZE): History =
            if (text.isNullOrEmpty()) History()
            else History(text.split(",").map { it.toFloatOrNull() }.takeLast(size))
    }
}
