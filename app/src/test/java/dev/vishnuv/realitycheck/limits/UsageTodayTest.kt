package dev.vishnuv.realitycheck.limits

import android.app.usage.UsageEvents.Event
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageTodayTest {

    private val zone = ZoneId.of("Asia/Kolkata")
    private val min = 60_000L
    private val chrome = "com.android.chrome"
    private val RESUMED = Event.ACTIVITY_RESUMED
    private val PAUSED = Event.ACTIVITY_PAUSED

    private fun at(day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(2026, 11, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private class FakeSource(
        private val access: Boolean,
        private val all: List<UsageEvent>,
    ) : UsageSource {
        val asked = mutableListOf<Pair<Long, Long>>()
        override fun granted() = access
        override fun events(from: Long, to: Long): Sequence<UsageEvent> {
            asked += from to to
            return all.filter { it.time >= from && it.time < to }.sortedBy { it.time }.asSequence()
        }
    }

    private fun ev(type: Int, pkg: String, time: Long) = UsageEvent(type, pkg, "Main", time)

    private fun usage(source: UsageSource) = UsageToday(source) { zone }

    @Test
    fun noAccessGivesNull() {
        val source = FakeSource(false, listOf(ev(RESUMED, chrome, at(3, 9, 0))))
        val today = usage(source)
        val now = at(3, 10, 0)

        assertNull(today.used(chrome, now))
        assertNull(today.all(now))
        assertTrue(source.asked.isEmpty())
    }

    @Test
    fun sessionOpenAtMidnightCountsFromMidnight() {
        val source = FakeSource(true, listOf(ev(RESUMED, chrome, at(2, 23, 50))))

        assertEquals(20 * min, usage(source).used(chrome, at(3, 0, 20)))
    }

    @Test
    fun newDayStartsAtZero() {
        val source = FakeSource(
            true,
            listOf(ev(RESUMED, chrome, at(2, 10, 0)), ev(PAUSED, chrome, at(2, 11, 0))),
        )

        assertEquals(0L, usage(source).used(chrome, at(3, 9, 0)))
    }

    @Test
    fun readsFromWarmUpToNow() {
        val source = FakeSource(true, emptyList())
        val now = at(3, 9, 0)
        val midnight = startOfDay(now, zone)

        usage(source).used(chrome, now)

        assertEquals(at(3, 0, 0), midnight)
        assertEquals(listOf((midnight - WARM_UP_MS) to midnight, midnight to now), source.asked)
        assertEquals(6 * 3_600_000L, WARM_UP_MS)
    }

    @Test
    fun allListsEveryAppUsedToday() {
        val source = FakeSource(
            true,
            listOf(
                ev(RESUMED, "yesterday.only", at(2, 8, 0)), ev(PAUSED, "yesterday.only", at(2, 9, 0)),
                ev(RESUMED, chrome, at(3, 8, 0)), ev(PAUSED, chrome, at(3, 8, 10)),
                ev(RESUMED, "app.two", at(3, 8, 10)), ev(PAUSED, "app.two", at(3, 8, 15)),
            ),
        )

        val all = usage(source).all(at(3, 9, 0))!!

        assertEquals(mapOf(chrome to 10 * min, "app.two" to 5 * min), all)
        assertFalse("yesterday.only" in all)
    }
}
