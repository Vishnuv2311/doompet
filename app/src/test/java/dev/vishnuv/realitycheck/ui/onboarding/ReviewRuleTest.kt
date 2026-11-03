package dev.vishnuv.realitycheck.ui.onboarding

import java.time.LocalDate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewRuleTest {
    private val first = LocalDate.of(2026, 11, 1)

    private fun due(
        firstDay: LocalDate? = first,
        today: LocalDate = LocalDate.of(2026, 11, 4),
        yesterdayCount: Int = 12,
        limit: Int = 30,
        deadNow: Boolean = false,
        watching: Boolean = true,
        asked: Boolean = false,
    ) = reviewDue(firstDay, today, yesterdayCount, limit, deadNow, watching, asked)

    @Test fun dueOnDayFourAfterASurvivedDay() = assertTrue(due())
    @Test fun notBeforeDayFour() = assertFalse(due(today = LocalDate.of(2026, 11, 3)))
    @Test fun notAfterADeadDay() = assertFalse(due(yesterdayCount = 30))
    @Test fun notAfterAnUnusedDay() = assertFalse(due(yesterdayCount = 0))
    @Test fun notWhileDead() = assertFalse(due(deadNow = true))
    @Test fun notWhileNotWatching() = assertFalse(due(watching = false))
    @Test fun onlyOnce() = assertFalse(due(asked = true))
    @Test fun notWithoutAFirstDay() = assertFalse(due(firstDay = null))
}
