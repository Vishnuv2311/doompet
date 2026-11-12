@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)


package dev.vishnuv.realitycheck.ui.home

import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TodayTest {
    @Test fun statusByStage() {
        assertEquals("All good.", Today(0, 30, "Cat", true).status)
        assertEquals("Bit tense.", Today(6, 30, "Cat", true).status)
        assertEquals("This is fine.", Today(18, 30, "Cat", true).status)
        assertEquals("I can see the light.", Today(29, 30, "Cat", true).status)
        assertEquals("Cat didn't make it.", Today(30, 30, "Cat", true).status)
    }

    // Only a scene that dies sees the light near the end
    @Test fun nearTheEndByEnding() {
        assertEquals("I feel awful.", Today(29, 30, "Puppy", true, Ending.HURT).status)
        assertEquals("I feel awful.", Today(29, 30, "Baby", true, Ending.VERY_SICK).status)
        assertEquals("I can see the light.", Today(29, 30, "Cat", true, Ending.DIES).status)
    }

    @Test fun titleIsTheStatus() {
        assertEquals("Cat didn't make it.", Today(30, 30, "Cat", true).title)
        assertEquals("All good.", Today(0, 30, "Cat", true).title)
    }

    @Test fun stageRunsToFiveWhenDead() {
        assertEquals(0, Today(0, 30, "Cat", true).stage)
        assertEquals(4, Today(29, 30, "Cat", true).stage)
        assertEquals(5, Today(30, 30, "Cat", true).stage)
    }

    @Test fun raisingLimitRevives() {
        assertFalse(Today(34, 40, "Cat", true).dead)
        assertTrue(Today(34, 30, "Cat", true).dead)
    }

    @Test fun leftNeverNegative() {
        assertEquals(0, Today(34, 30, "Cat", true).left)
        assertEquals(6, Today(24, 30, "Cat", true).left)
    }

    @Test fun millisToMidnightAcrossDst() {
        // Clocks go back at 02:00 on 2026-10-25 in London, so 23:00 is one hour from midnight
        val london = ZoneId.of("Europe/London")
        assertEquals(3_600_000L, millisToMidnight(ZonedDateTime.of(2026, 10, 25, 23, 0, 0, 0, london)))
        // The day the clocks go back is 25 hours long
        assertEquals(25 * 3_600_000L, millisToMidnight(ZonedDateTime.of(2026, 10, 25, 0, 0, 0, 0, london)))
    }

    @Test fun todayKeyTicksAtMidnight() = runTest {
        val zone = ZoneId.of("Asia/Kolkata")
        val start = ZonedDateTime.of(2026, 11, 3, 23, 59, 59, 900_000_000, zone)
        val clock = { start.plusNanos(testScheduler.currentTime * 1_000_000L) }
        val keys = mutableListOf<String>()
        backgroundScope.launch { todayKey(clock).toList(keys) }
        runCurrent()
        assertEquals(listOf("2026-11-03"), keys)
        advanceTimeBy(100)
        runCurrent()
        assertEquals(listOf("2026-11-03"), keys)
        advanceTimeBy(100)
        runCurrent()
        assertEquals(listOf("2026-11-03", "2026-11-04"), keys)
    }

    @Test fun dayFlowReadsTheClockAgainOnATick() = runTest {
        val zone = ZoneId.of("Asia/Kolkata")
        // Wall time jumps past midnight while virtual time (the delay) doesn't move: the phone slept
        var wall = ZonedDateTime.of(2026, 11, 3, 22, 0, 0, 0, zone)
        val ticks = MutableStateFlow(0)
        val keys = mutableListOf<String>()
        backgroundScope.launch { dayFlow(ticks) { wall }.toList(keys) }
        runCurrent()
        assertEquals(listOf("2026-11-03"), keys)
        wall = ZonedDateTime.of(2026, 11, 4, 7, 0, 0, 0, zone)
        runCurrent()
        assertEquals(listOf("2026-11-03"), keys)
        ticks.value++
        runCurrent()
        assertEquals(listOf("2026-11-03", "2026-11-04"), keys)
        // A tick on the same day adds nothing
        ticks.value++
        runCurrent()
        assertEquals(listOf("2026-11-03", "2026-11-04"), keys)
    }
}
