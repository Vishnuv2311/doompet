package dev.vishnuv.realitycheck.service

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class StayCountTest {
    private val totals = mapOf("2026-11-06" to 42, "2026-11-07" to 3)
    private val read = mutableListOf<String>()
    private val dayTotal: suspend (String) -> Int = { read += it; totals.getValue(it) }

    @Test fun `a stay within one day shows the day's count`() = runTest {
        val stay = StayCount("2026-11-06")
        assertEquals(41, stay.shown("2026-11-06", 41, dayTotal))
        assertEquals(42, stay.shown("2026-11-06", 42, dayTotal))
        assertEquals(emptyList<String>(), read)
    }

    @Test fun `a stay past midnight keeps counting up from the evening`() = runTest {
        val stay = StayCount("2026-11-06")
        assertEquals(42, stay.shown("2026-11-06", 42, dayTotal))
        assertEquals(43, stay.shown("2026-11-07", 1, dayTotal))
        assertEquals(44, stay.shown("2026-11-07", 2, dayTotal))
        // The evening's total is read once, at the first reel after midnight
        assertEquals(listOf("2026-11-06"), read)
    }

    @Test fun `the next stay counts from midnight`() = runTest {
        StayCount("2026-11-06").shown("2026-11-07", 1, dayTotal)
        assertEquals(3, StayCount("2026-11-07").shown("2026-11-07", 3, dayTotal))
    }

}
