package dev.vishnuv.realitycheck.health

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthTest {
    @Test fun `a day's result`() {
        assertEquals(HealthResult.COUNTED, HealthDay(reads = 3, viewer = true, toldApart = true, counted = true).result())
        assertEquals(HealthResult.VIEWER_ONLY, HealthDay(reads = 3, viewer = true).result())
        assertEquals(HealthResult.NOT_FOUND, HealthDay(reads = HealthDay.MIN_READS).result())
        // A short visit that never reached the reels says nothing
        assertNull(HealthDay(reads = HealthDay.MIN_READS - 1).result())
    }

    @Test fun `a day survives prefs`() {
        val d = HealthDay(reads = 12, viewer = true, toldApart = false, counted = false)
        assertEquals(d, HealthDay.decode(d.encode()))
        assertNull(HealthDay.decode("garbage"))
        assertNull(HealthDay.decode(null))
    }

    private fun facts(onboarded: Boolean = true, ever: Boolean = true, enabled: Boolean = true, today: Boolean = true, yesterday: Boolean = true) =
        TrackingFacts(onboarded, ever, enabled, today, yesterday)

    @Test fun `tracking states`() {
        assertEquals(TrackingState.FINE, trackingState(facts()))
        assertEquals(TrackingState.OFF, trackingState(facts(enabled = false)))
        // On, but no app switch seen for two days: Android stopped it
        assertEquals(TrackingState.STALLED, trackingState(facts(today = false, yesterday = false)))
        // One quiet day is just a quiet day so far
        assertEquals(TrackingState.FINE, trackingState(facts(today = false)))
        // Never set up: nothing to warn about
        assertEquals(TrackingState.FINE, trackingState(facts(onboarded = false, enabled = false)))
        assertEquals(TrackingState.FINE, trackingState(facts(ever = false, enabled = false)))
    }

    @Test fun `warnings are spaced and stop after a few`() {
        var log = WarnLog.RESET
        assertTrue(log.shouldWarn(TrackingState.OFF, 100))
        log = log.warned(100)
        assertFalse(log.shouldWarn(TrackingState.OFF, 101))
        assertTrue(log.shouldWarn(TrackingState.OFF, 102))
        log = log.warned(102).warned(104)
        assertFalse(log.shouldWarn(TrackingState.OFF, 200))
        assertFalse(WarnLog.RESET.shouldWarn(TrackingState.FINE, 100))
    }
}
