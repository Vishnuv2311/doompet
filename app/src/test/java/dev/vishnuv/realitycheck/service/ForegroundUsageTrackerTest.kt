package dev.vishnuv.realitycheck.service

import android.app.usage.UsageEvents.Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ForegroundUsageTrackerTest {

    private val day = 1_000_000L
    private val min = 60_000L

    private fun tracker() = ForegroundUsageTracker().apply { startDay(day) }

    @Test
    fun `ongoing session counts toward usage`() {
        val t = tracker()
        t.onEvent(Event.ACTIVITY_RESUMED, "insta", "Main", day)

        assertEquals("insta", t.foregroundPackage)
        assertEquals(40 * min, t.usageMillis("insta", day + 40 * min))
    }

    @Test
    fun `closed sessions accumulate`() {
        val t = tracker()
        t.onEvent(Event.ACTIVITY_RESUMED, "insta", "Main", day)
        t.onEvent(Event.ACTIVITY_PAUSED, "insta", "Main", day + 5 * min)
        t.onEvent(Event.ACTIVITY_RESUMED, "launcher", "Home", day + 5 * min)
        t.onEvent(Event.ACTIVITY_RESUMED, "insta", "Main", day + 10 * min)

        assertEquals(8 * min, t.usageMillis("insta", day + 13 * min))
        assertEquals(5 * min, t.usageMillis("launcher", day + 13 * min))
    }

    @Test
    fun `in-app navigation keeps one session`() {
        val t = tracker()
        t.onEvent(Event.ACTIVITY_RESUMED, "insta", "Main", day)
        t.onEvent(Event.ACTIVITY_RESUMED, "insta", "Reels", day + 1 * min)
        // Late pause of the previous activity must not end the session
        t.onEvent(Event.ACTIVITY_PAUSED, "insta", "Main", day + 1 * min)

        assertEquals("insta", t.foregroundPackage)
        assertEquals(20 * min, t.usageMillis("insta", day + 20 * min))
    }

    @Test
    fun `late pause after another app resumed is ignored`() {
        val t = tracker()
        t.onEvent(Event.ACTIVITY_RESUMED, "settings", "Home", day)
        t.onEvent(Event.ACTIVITY_RESUMED, "launcher", "Home", day + 2 * min)
        t.onEvent(Event.ACTIVITY_PAUSED, "settings", "Home", day + 3 * min)

        assertEquals("launcher", t.foregroundPackage)
        assertEquals(2 * min, t.usageMillis("settings", day + 10 * min))
    }

    @Test
    fun `pause of foreground activity clears foreground app`() {
        val t = tracker()
        t.onEvent(Event.ACTIVITY_RESUMED, "insta", "Main", day)
        t.onEvent(Event.ACTIVITY_PAUSED, "insta", "Main", day + 4 * min)

        assertNull(t.foregroundPackage)
        assertEquals(4 * min, t.usageMillis("insta", day + 30 * min))
    }

    @Test
    fun `time while powered off is not counted`() {
        val t = tracker()
        t.onEvent(Event.ACTIVITY_RESUMED, "insta", "Main", day)
        t.onEvent(Event.DEVICE_SHUTDOWN, "android", null, day + 3 * min)
        t.onEvent(Event.DEVICE_STARTUP, "android", null, day + 60 * min)
        t.onEvent(Event.ACTIVITY_RESUMED, "launcher", "Home", day + 61 * min)

        assertEquals(3 * min, t.usageMillis("insta", day + 70 * min))
    }

    @Test
    fun `new day resets usage and carries the open session from midnight`() {
        val t = tracker()
        t.onEvent(Event.ACTIVITY_RESUMED, "insta", "Main", day + 10 * min)
        val nextDay = day + 24 * 60 * min
        t.startDay(nextDay)

        assertEquals("insta", t.foregroundPackage)
        assertEquals(5 * min, t.usageMillis("insta", nextDay + 5 * min))
    }
}
