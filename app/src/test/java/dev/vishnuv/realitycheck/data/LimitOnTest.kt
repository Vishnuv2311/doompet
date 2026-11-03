package dev.vishnuv.realitycheck.data

import org.junit.Assert.assertEquals
import org.junit.Test

class LimitOnTest {
    private val h = listOf(LimitDay(BEFORE_RECORDS, 30), LimitDay("2026-10-20", 50), LimitDay("2026-10-25", 40))

    @Test fun noHistoryUsesTheSetting() = assertEquals(30, limitOn("2026-10-01", emptyList(), 30, "2026-11-03"))

    @Test fun beforeTheFirstChangeUsesTheOldLimit() = assertEquals(30, limitOn("2026-10-19", h, 40, "2026-11-03"))

    @Test fun aChangeHoldsUntilTheNext() {
        assertEquals(50, limitOn("2026-10-20", h, 40, "2026-11-03"))
        assertEquals(50, limitOn("2026-10-24", h, 40, "2026-11-03"))
        assertEquals(40, limitOn("2026-10-30", h, 40, "2026-11-03"))
    }

    @Test fun pastDaysKeepTheirLimit() = assertEquals(30, limitOn("2026-10-10", h + LimitDay("2026-11-03", 100), 100, "2026-11-03"))

    @Test fun todayUsesTheSettingEvenIfTheRowIsMissing() = assertEquals(45, limitOn("2026-11-03", h, 45, "2026-11-03"))
}
