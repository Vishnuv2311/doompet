package dev.vishnuv.realitycheck.stats

import android.app.usage.UsageEvents.Event
import dev.vishnuv.realitycheck.util.lastDays
import dev.vishnuv.realitycheck.util.nextDay
import dev.vishnuv.realitycheck.util.startOfDay
import org.junit.Assert.assertEquals
import org.junit.Test

class DailyUsageTest {

    private val min = 60_000L
    private val day1 = startOfDay(1_760_000_000_000L)
    private val day2 = nextDay(day1)
    private val day3 = nextDay(day2)

    private fun resumed(pkg: String, time: Long) = UsageEvent(Event.ACTIVITY_RESUMED, pkg, "Main", time)
    private fun paused(pkg: String, time: Long) = UsageEvent(Event.ACTIVITY_PAUSED, pkg, "Main", time)

    @Test
    fun `sessions land on their own day`() {
        val usage = dailyUsage(
            sequenceOf(
                resumed("insta", day1 + 60 * min), paused("insta", day1 + 90 * min),
                resumed("yt", day2 + 10 * min), paused("yt", day2 + 25 * min),
            ),
            from = day1,
            to = day3,
        )

        assertEquals(mapOf("insta" to 30 * min), usage[day1])
        assertEquals(mapOf("yt" to 15 * min), usage[day2])
    }

    @Test
    fun `session open at midnight is split between the days`() {
        val usage = dailyUsage(
            sequenceOf(resumed("insta", day2 - 20 * min), paused("insta", day2 + 5 * min)),
            from = day1,
            to = day3,
        )

        assertEquals(20 * min, usage[day1]?.get("insta"))
        assertEquals(5 * min, usage[day2]?.get("insta"))
    }

    @Test
    fun `today is cut off at now, including the session in progress`() {
        val now = day2 + 50 * min
        val usage = dailyUsage(sequenceOf(resumed("insta", day2 + 30 * min)), from = day1, to = now)

        assertEquals(20 * min, usage[day2]?.get("insta"))
    }

    @Test
    fun `days without events are present and empty`() {
        val usage = dailyUsage(emptySequence(), from = day1, to = day3 + min)

        assertEquals(listOf(day1, day2, day3), usage.keys.toList())
        assertEquals(emptyMap<String, Long>(), usage[day2])
    }

    @Test
    fun `last days end with today, oldest first`() {
        assertEquals(listOf(day1, day2, day3), lastDays(day3 + 5 * min, 3))
    }
}
