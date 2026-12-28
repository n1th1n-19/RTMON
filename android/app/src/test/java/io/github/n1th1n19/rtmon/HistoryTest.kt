package io.github.n1th1n19.rtmon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HistoryTest {

    @Test fun `keeps only the newest readings`() {
        val history = (1..30).fold(History()) { h, i -> h.add(i.toFloat()) }
        assertEquals(History.SIZE, history.points.size)
        assertEquals(30f, history.latest)
        assertEquals(11f, history.points.first())
    }

    @Test fun `the newest reading sits at the right edge`() {
        assertEquals(listOf(listOf(18 to 5f, 19 to 6f)), History(listOf(5f, 6f)).runs())
    }

    @Test fun `a pause splits the line`() {
        val history = History(listOf(1f, 2f)).addGap().add(3f)
        assertEquals(listOf(listOf(16 to 1f, 17 to 2f), listOf(19 to 3f)), history.runs())
    }

    @Test fun `repeated pauses add one gap`() {
        assertEquals(History(), History().addGap())
        assertEquals(listOf(1f, null), History(listOf(1f)).addGap().addGap().points)
    }

    @Test fun `survives being saved and loaded`() {
        val history = History(listOf(1.5f, null, 0f))
        assertEquals(history, History.decode(history.encode()))
        assertEquals(History(), History.decode(null))
        assertEquals(History(), History.decode(History().encode()))
        assertNull(History.decode("-").latest)
    }

    @Test fun `scale follows the busiest reading above a floor`() {
        assertEquals(64f, History(listOf(3f, null)).scale(64f))
        assertEquals(500f, History(listOf(3f, null, 500f)).scale(64f))
    }
}
