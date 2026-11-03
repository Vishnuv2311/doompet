package dev.vishnuv.realitycheck.ui.record

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeekChartTest {
    private fun week(counts: List<Int>, limit: Int = 30): List<RecordDay> =
        counts.mapIndexed { i, n ->
            RecordDay(
                date = LocalDate.of(2026, 10, 28).plusDays(i.toLong()),
                count = n,
                limit = limit,
                tracked = true,
                isToday = i == counts.lastIndex,
                watched = true,
            )
        }

    @Test fun niceCeilingRoundsUp() {
        assertEquals(1f, niceCeiling(0f), 0f)
        assertEquals(10f, niceCeiling(7f), 0f)
        assertEquals(100f, niceCeiling(100f), 0f)
        assertEquals(250f, niceCeiling(201f), 0f)
        assertEquals(50f, niceCeiling(42f), 0f)
        assertEquals(0.5f, niceCeiling(0.3f), 0f)
    }

    @Test fun chartTopCoversCountsAndLimit() {
        assertEquals(50f, chartTop(week(listOf(12, 30, 45, 8, 0, 21, 17))), 0f)
    }

    @Test fun chartTopOfAnEmptyWeekFollowsTheLimit() {
        assertEquals(50f, chartTop(week(List(7) { 0 })), 0f)
    }

    @Test fun chartTopFollowsAnOutlierDay() {
        assertEquals(500f, chartTop(week(listOf(0, 0, 0, 480, 0, 0, 0))), 0f)
    }

    @Test fun chartTopFollowsALimitAboveEveryCount() {
        assertEquals(250f, chartTop(week(List(7) { 5 }, limit = 201)), 0f)
    }

    @Test fun chartTopOfNoDaysIsTen() {
        assertEquals(10f, chartTop(emptyList()), 0f)
    }

    private fun day(tracked: Boolean = true, watched: Boolean = true, isToday: Boolean = false, count: Int = 0) =
        RecordDay(LocalDate.of(2026, 11, 2), count, 30, tracked, isToday, watched)

    @Test fun hasBarForAWatchedZeroAndForToday() {
        assertTrue(hasBar(day()))
        assertTrue(hasBar(day(watched = false, isToday = true)))
    }

    @Test fun noBarForANotWatchingOrUntrackedDay() {
        assertFalse(hasBar(day(watched = false)))
        assertFalse(hasBar(day(tracked = false)))
    }
}
