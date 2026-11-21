package dev.vishnuv.realitycheck.util

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class WatchTest {

    @Test
    fun `listed and running is on`() = assertEquals(Watch.ON, watchOf(listed = true, running = true))

    @Test
    fun `not listed is off, running or not`() {
        assertEquals(Watch.OFF, watchOf(listed = false, running = false))
        // Turned off in Settings a moment ago: the service may not have heard yet
        assertEquals(Watch.OFF, watchOf(listed = false, running = true))
    }

    // Xiaomi without Autostart, or a crash: Android keeps the service listed but never starts it again
    @Test
    fun `listed but not running is stopped`() = assertEquals(Watch.STOPPED, watchOf(listed = true, running = false))

    @Test
    fun `a stopped read waits once and reads again`() = runTest {
        val reads = ArrayDeque(listOf(Watch.STOPPED, Watch.ON))
        var waits = 0
        assertEquals(Watch.ON, settleWatch(read = { reads.removeFirst() }, wait = { waits++ }))
        assertEquals(1, waits)
    }

    @Test
    fun `still stopped after the wait stays stopped`() = runTest {
        assertEquals(Watch.STOPPED, settleWatch(read = { Watch.STOPPED }, wait = {}))
    }

    @Test
    fun `on or off answers at once`() = runTest {
        var waits = 0
        assertEquals(Watch.ON, settleWatch(read = { Watch.ON }, wait = { waits++ }))
        assertEquals(Watch.OFF, settleWatch(read = { Watch.OFF }, wait = { waits++ }))
        assertEquals(0, waits)
    }

    // On a cold start Android may take a few seconds to bind the service
    @Test
    fun `the wait covers a cold start, then shrinks to the usual grace`() {
        assertEquals(5_000L, bindGraceMs(processAgeMs = 0))
        assertEquals(3_000L, bindGraceMs(processAgeMs = 2_000))
        assertEquals(1_500L, bindGraceMs(processAgeMs = 4_000))
        assertEquals(1_500L, bindGraceMs(processAgeMs = 60_000))
    }
}
