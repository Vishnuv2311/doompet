package dev.vishnuv.realitycheck.stats

import org.junit.Assert.assertEquals
import org.junit.Test

class StatsSeriesTest {

    @Test
    fun `rows are summed per day and missing days are zero`() {
        val rows = listOf(10L to 3L, 10L to 4L, 30L to 1L, 99L to 50L)

        assertEquals(listOf(7L, 0L, 1L), dailySeries(listOf(10L, 20L, 30L), rows, { it.first }, { it.second }))
    }

    @Test
    fun `axis top rounds up to a round number`() {
        assertEquals(1f, niceCeiling(0f))
        assertEquals(10f, niceCeiling(7f))
        assertEquals(100f, niceCeiling(100f))
        assertEquals(250f, niceCeiling(201f))
        assertEquals(50f, niceCeiling(42f))
        assertEquals(0.5f, niceCeiling(0.3f), 1e-6f)
    }
}
