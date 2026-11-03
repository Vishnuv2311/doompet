package dev.vishnuv.realitycheck.limits

import org.junit.Assert.assertEquals
import org.junit.Test

class LimitRulesTest {
    @Test fun underTheLimitChecksInWhenItRunsOut() =
        assertEquals(Verdict.CheckIn(18 * 60_000L), verdict(45, 27 * 60_000L, false))

    @Test fun overLimitBlocks() =
        assertEquals(Verdict.Block(52 * 60_000L, 15), verdict(15, 52 * 60_000L, false))

    @Test fun exactlyAtTheLimitBlocks() =
        assertEquals(Verdict.Block(45 * 60_000L, 45), verdict(45, 45 * 60_000L, false))

    @Test fun lastSecondStillWaitsASecond() =
        assertEquals(Verdict.CheckIn(1_000L), verdict(45, 45 * 60_000L - 200, false))

    @Test fun freeWithoutLimitAccessOrWhenExempt() {
        assertEquals(Verdict.Free, verdict(null, 99 * 60_000L, false))
        assertEquals(Verdict.Free, verdict(45, null, false))
        assertEquals(Verdict.Free, verdict(45, 99 * 60_000L, true))
    }

    @Test fun steps() {
        assertEquals(60, stepMinutes(55, +1)); assertEquals(75, stepMinutes(60, +1)); assertEquals(55, stepMinutes(60, -1))
        assertEquals(5, stepMinutes(5, -1)); assertEquals(720, stepMinutes(720, +1))
    }

    @Test fun pausedReasonOrder() {
        assertEquals(listOf(Access.USAGE, Access.ACCESSIBILITY), missingAccess(false, false))
        assertEquals(listOf(Access.ACCESSIBILITY), missingAccess(true, false))
        assertEquals(emptyList<Access>(), missingAccess(true, true))
    }
}
