package dev.vishnuv.realitycheck.ui.onboarding

import java.time.LocalDate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewRuleTest {
    private val first = LocalDate.of(2026, 11, 1)
    private val never = ReviewHistory(asks = 0, lastAsked = null)

    private fun due(
        moment: HappyMoment = HappyMoment.SURVIVED_DAY,
        firstDay: LocalDate? = first,
        today: LocalDate = LocalDate.of(2026, 11, 4),
        history: ReviewHistory = never,
        yesterdayCount: Int = 12,
        limit: Int = 30,
        deadNow: Boolean = false,
        watching: Boolean = true,
    ) = reviewDue(moment, firstDay, today, history, yesterdayCount, limit, deadNow, watching)

    @Test fun dueOnDayFourAfterASurvivedDay() = assertTrue(due())
    @Test fun notBeforeDayFour() = assertFalse(due(today = LocalDate.of(2026, 11, 3)))
    @Test fun notAfterADeadDay() = assertFalse(due(yesterdayCount = 30))
    @Test fun notAfterAnUnusedDay() = assertFalse(due(yesterdayCount = 0))
    @Test fun notWhileDead() = assertFalse(due(deadNow = true))
    @Test fun notWhileNotWatching() = assertFalse(due(watching = false))
    @Test fun notWithoutAFirstDay() = assertFalse(due(firstDay = null))

    @Test fun sceneMadeCountsOnTheFirstDay() =
        assertTrue(due(HappyMoment.SCENE_MADE, today = first, yesterdayCount = 0, deadNow = true, watching = false))
    @Test fun marketSceneCountsOnTheFirstDay() =
        assertTrue(due(HappyMoment.MARKET_SCENE, today = first, yesterdayCount = 0, deadNow = true, watching = false))
    @Test fun sceneMadeNotBeforeOnboardingEnds() = assertFalse(due(HappyMoment.SCENE_MADE, firstDay = null))

    @Test fun notWithinThirtyDaysOfTheLastAsk() =
        assertFalse(due(HappyMoment.SCENE_MADE, history = ReviewHistory(1, LocalDate.of(2026, 10, 6))))
    @Test fun againThirtyDaysAfterTheLastAsk() =
        assertTrue(due(HappyMoment.SCENE_MADE, history = ReviewHistory(1, LocalDate.of(2026, 10, 5))))
    @Test fun anOldAskWithNoDayDoesNotBlock() = assertTrue(due(history = ReviewHistory(1, null)))
    @Test fun neverAfterThreeAsks() =
        assertFalse(due(HappyMoment.SCENE_MADE, history = ReviewHistory(MAX_REVIEW_ASKS, LocalDate.of(2026, 1, 1))))
}
