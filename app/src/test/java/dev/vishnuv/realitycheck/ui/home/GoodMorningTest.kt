package dev.vishnuv.realitycheck.ui.home

import java.time.LocalDate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoodMorningTest {
    private val today = LocalDate.of(2026, 11, 11)

    private fun due(
        onboarded: Boolean = true,
        lastShown: LocalDate? = null,
        yesterdayCount: Int = 12,
        yesterdayLimit: Int = 30,
        deadNow: Boolean = false,
    ) = goodMorningDue(onboarded, today, lastShown, yesterdayCount, yesterdayLimit, deadNow)

    @Test fun `the first Home after a day the pet survived`() = assertTrue(due())

    @Test fun `once a day`() = assertFalse(due(lastShown = today))

    @Test fun `again the next good morning`() = assertTrue(due(lastShown = today.minusDays(1)))

    @Test fun `not after a day over the limit`() {
        assertFalse(due(yesterdayCount = 30))
        assertFalse(due(yesterdayCount = 41))
    }

    // 0 reels yesterday isn't a day the pet lived through, it's a day nobody used
    @Test fun `not after a day nothing was counted`() = assertFalse(due(yesterdayCount = 0))

    @Test fun `not while the pet is at its limit today`() = assertFalse(due(deadNow = true))

    @Test fun `not during setup`() = assertFalse(due(onboarded = false))

    // A clock set back mustn't bring it out twice
    @Test fun `not when it was last shown on a later day`() = assertFalse(due(lastShown = today.plusDays(1)))
}
