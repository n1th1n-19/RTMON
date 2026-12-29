package io.github.n1th1n19.rtmon

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsTest {

    @Test fun `parses the aggregate cpu line`() {
        assertEquals(CpuTimes(total = 360, idle = 90), Stats.parseCpuLine("cpu  10 20 30 40 50 60 70 80 0 0"))
    }

    @Test fun `rejects other or missing cpu lines`() {
        assertNull(Stats.parseCpuLine(null))
        assertNull(Stats.parseCpuLine(""))
        assertNull(Stats.parseCpuLine("cpu0 10 20 30 40 50 60 70 80"))
        assertNull(Stats.parseCpuLine("cpu 10 20 30"))
    }

    @Test fun `cpu percent is busy time over total time`() {
        assertEquals(25f, Stats.cpuPercent(CpuTimes(100, 50), CpuTimes(200, 125))!!, 0.01f)
    }

    @Test fun `cpu percent needs two comparable readings`() {
        assertNull(Stats.cpuPercent(null, CpuTimes(200, 100)))
        assertNull(Stats.cpuPercent(CpuTimes(200, 100), CpuTimes(200, 100)))
        assertNull(Stats.cpuPercent(CpuTimes(200, 100), CpuTimes(50, 20))) // counters reset
    }

    @Test fun `clock load sums all cores`() {
        assertEquals(40f, Stats.clockPercent(listOf(500L to 1000L, 1100L to 3000L))!!, 0.01f)
        assertNull(Stats.clockPercent(emptyList()))
    }

    @Test fun `network speed uses the real time between readings`() {
        assertEquals(2000f, Stats.bytesPerSecond(1000, 11000, 5000)!!, 0.01f)
        assertNull(Stats.bytesPerSecond(null, 11000, 5000))
        assertNull(Stats.bytesPerSecond(11000, 1000, 5000)) // reboot
        assertNull(Stats.bytesPerSecond(1000, 11000, 0))
    }

    @Test fun `formats values with a separate unit`() {
        assertEquals(Measure("48%", ""), Stats.measure(Stat.CPU, 47.6f))
        assertEquals(Measure("--", ""), Stats.measure(Stat.NETWORK, null))
        assertEquals(Measure("0", "B/s"), Stats.measure(Stat.NETWORK, 0f))
        assertEquals(Measure("1.5", "KB/s"), Stats.measure(Stat.NETWORK, 1536f))
        assertEquals(Measure("180", "KB/s"), Stats.measure(Stat.NETWORK, 180f * 1024))
        assertEquals(Measure("1.2", "MB/s"), Stats.measure(Stat.NETWORK, 1.2f * 1024 * 1024))
        assertEquals(Measure("250", "MB/s"), Stats.measure(Stat.NETWORK, 250f * 1024 * 1024))
    }

    @Test fun `formats the extra readings`() {
        assertEquals("37 GB", Stats.gigabytes(37_400_000_000))
        assertEquals("1.5 GB", Stats.gigabytes(1_500_000_000))
        assertEquals("1.2 TB", Stats.gigabytes(1_200_000_000_000))
        assertEquals("3d 14h", Stats.duration(86 * 3_600_000L + 59_000))
        assertEquals("14h 5m", Stats.duration((14 * 60 + 5) * 60_000L))
        assertEquals("0m", Stats.duration(59_000))
        assertEquals("2.8 GHz", Stats.gigahertz(2_790_000))
        assertEquals(Measure("004218", "MB"), Stats.odometer(4_218_900_000))
        assertEquals(Measure("001000", "GB"), Stats.odometer(1_000_000_000_000))
        assertEquals("------", Stats.odometer(null).number)
    }

    @Test fun `a clock gets a refresh just after each minute`() {
        assertEquals(5_000, Stats.nextRefresh(51_000, 5_000, clock = false))
        assertEquals(9_020, Stats.nextRefresh(51_000, 5_000, clock = true))
        assertEquals(5_020, Stats.nextRefresh(55_000, 5_000, clock = true))
        assertEquals(5_000, Stats.nextRefresh(58_000, 5_000, clock = true))
        assertEquals(5_000, Stats.nextRefresh(0, 5_000, clock = true))
        assertEquals(30_020, Stats.nextRefresh(30_000, 60_000, clock = true))
        assertEquals(18_020, Stats.nextRefresh(42_000, 15_000, clock = true))
        assertEquals(15_000, Stats.nextRefresh(0, 15_000, clock = true))
    }

    @Test fun `speeds never need more than four characters`() {
        var bytes = 1f
        while (bytes < 900f * 1024 * 1024) {
            val number = Stats.measure(Stat.NETWORK, bytes).number
            assertTrue("$bytes gave $number", number.length <= 4)
            bytes *= 1.003f
        }
    }

    @Test fun `numbers use latin digits in every language`() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"))
            assertEquals("1.5", Stats.measure(Stat.NETWORK, 1536f).number)
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test fun `only high load and low battery need attention`() {
        assertTrue(Stats.needsAttention(Stat.CPU, 90f))
        assertFalse(Stats.needsAttention(Stat.CPU, 89f))
        assertTrue(Stats.needsAttention(Stat.BATTERY, 15f))
        assertFalse(Stats.needsAttention(Stat.BATTERY, 100f))
        assertFalse(Stats.needsAttention(Stat.NETWORK, 1e9f))
        assertFalse(Stats.needsAttention(Stat.RAM, null))
    }
}
