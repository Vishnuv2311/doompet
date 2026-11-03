package dev.vishnuv.realitycheck.service

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import dev.vishnuv.realitycheck.limits.OPEN_GRACE_MIN
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LimitWatchTest {
    private val chrome = "com.android.chrome"
    private val settings = "com.android.settings"
    private val min = 60_000L

    private data class Blocked(val packageName: String, val usedMs: Long, val limitMinutes: Int)

    // Fakes that count usage reads and record blocks, on a StandardTestDispatcher scope
    private inner class Rig(test: TestScope, start: Map<String, Int> = emptyMap(), val exemptApps: Set<String> = emptySet()) {
        val limits = MutableStateFlow(start)
        var used: Long? = 0L
        var gate: CompletableDeferred<Unit>? = null
        var reads = 0
        val blocks = mutableListOf<Blocked>()
        val warned = mutableListOf<Pair<String, Long>>() // package, virtual time of the warning
        val graceEnds = mutableMapOf<String, Long>() // virtual time an opening ends
        val watch = LimitWatch(
            scope = CoroutineScope(StandardTestDispatcher(test.testScheduler)),
            limits = limits,
            // The gate ignores cancellation, as a blocking read on Dispatchers.IO finishes anyway
            usedToday = { reads++; gate?.let { withContext(NonCancellable) { it.await() } }; used },
            exempt = { it in exemptApps },
            graceLeftMs = { maxOf(0L, (graceEnds[it] ?: 0L) - test.testScheduler.currentTime) },
            warn = { warned += it to test.testScheduler.currentTime },
            block = { p, u, l -> blocks += Blocked(p, u, l) },
        )
    }

    @Test fun noLimitsNeverReadsUsage() = runTest {
        val rig = Rig(this)
        runCurrent()
        val apps = listOf(chrome, "com.whatsapp", "launcher", "com.instagram.android", "com.google.android.youtube", "lock screen")
        repeat(50) { rig.watch.onFront(apps[it % apps.size]) }
        runCurrent()
        val before = testScheduler.currentTime
        advanceUntilIdle()
        assertEquals(before, testScheduler.currentTime) // nothing was scheduled
        assertEquals(0, rig.reads)
        assertEquals(emptyList<Blocked>(), rig.blocks)
        rig.watch.release()
    }

    @Test fun unlimitedAppNeverReadsUsage() = runTest {
        val rig = Rig(this, mapOf(chrome to 45))
        runCurrent()
        repeat(10) { rig.watch.onFront("com.whatsapp") }
        advanceUntilIdle()
        assertEquals(0, rig.reads)
        rig.watch.release()
    }

    @Test fun underLimitChecksOnceWhenTimeRunsOut() = runTest {
        val rig = Rig(this, mapOf(chrome to 45))
        rig.used = 27 * min
        runCurrent()
        rig.watch.onFront(chrome)
        runCurrent()
        assertEquals(1, rig.reads)
        advanceTimeBy(18 * min - 1)
        runCurrent()
        assertEquals(1, rig.reads)
        assertEquals(emptyList<Blocked>(), rig.blocks)
        rig.used = 45 * min
        advanceTimeBy(1)
        runCurrent()
        assertEquals(2, rig.reads)
        assertEquals(listOf(Blocked(chrome, 45 * min, 45)), rig.blocks)
        rig.watch.release()
    }

    @Test fun leavingCancelsTheCheck() = runTest {
        val rig = Rig(this, mapOf(chrome to 45))
        rig.used = 27 * min
        runCurrent()
        rig.watch.onFront(chrome)
        runCurrent()
        rig.watch.onFront("launcher")
        rig.used = 99 * min
        advanceUntilIdle()
        assertEquals(1, rig.reads)
        assertEquals(emptyList<Blocked>(), rig.blocks)
        rig.watch.release()
    }

    @Test fun overLimitBlocksAtOnce() = runTest {
        val rig = Rig(this, mapOf(chrome to 15))
        rig.used = 52 * min
        runCurrent()
        rig.watch.onFront(chrome)
        runCurrent()
        assertEquals(0L, testScheduler.currentTime)
        assertEquals(listOf(Blocked(chrome, 52 * min, 15)), rig.blocks)
        rig.watch.release()
    }

    @Test fun exemptAppNeverBlocks() = runTest {
        val rig = Rig(this, mapOf(settings to 5), exemptApps = setOf(settings))
        runCurrent()
        rig.watch.onFront(settings)
        runCurrent()
        val before = testScheduler.currentTime
        advanceUntilIdle()
        assertEquals(before, testScheduler.currentTime) // no timer
        assertEquals(emptyList<Blocked>(), rig.blocks)
        rig.watch.release()
    }

    @Test fun noUsageAccessNeverBlocks() = runTest {
        val rig = Rig(this, mapOf(chrome to 15))
        rig.used = null
        runCurrent()
        rig.watch.onFront(chrome)
        runCurrent()
        val before = testScheduler.currentTime
        advanceUntilIdle()
        assertEquals(before, testScheduler.currentTime) // no timer
        assertEquals(1, rig.reads)
        assertEquals(emptyList<Blocked>(), rig.blocks)
        rig.watch.release()
    }

    @Test fun limitArrivesWhileInFront() = runTest {
        val rig = Rig(this)
        rig.used = 52 * min
        runCurrent()
        rig.watch.onFront(chrome)
        runCurrent()
        assertEquals(0, rig.reads)
        rig.limits.value = mapOf(chrome to 15)
        runCurrent()
        assertEquals(listOf(Blocked(chrome, 52 * min, 15)), rig.blocks)
        rig.watch.release()
    }

    @Test fun staleReadIsIgnored() = runTest {
        val rig = Rig(this, mapOf(chrome to 15))
        val gate = CompletableDeferred<Unit>()
        rig.gate = gate
        rig.used = 52 * min
        runCurrent()
        rig.watch.onFront(chrome)
        runCurrent()
        assertEquals(1, rig.reads) // the read is running
        rig.watch.onFront("launcher")
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(emptyList<Blocked>(), rig.blocks)
        rig.watch.release()
    }

    @Test fun graceDelaysBlock() = runTest {
        val rig = Rig(this, mapOf(chrome to 15))
        rig.used = 52 * min
        rig.graceEnds[chrome] = OPEN_GRACE_MIN * min
        runCurrent()
        rig.watch.onFront(chrome)
        runCurrent()
        assertEquals(0, rig.reads) // no usage read while the opening runs
        advanceTimeBy(OPEN_GRACE_MIN * min - 1_000)
        runCurrent()
        assertEquals(emptyList<Blocked>(), rig.blocks)
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(listOf(Blocked(chrome, 52 * min, 15)), rig.blocks)
        rig.watch.release()
    }

    @Test fun blocksWhenGraceEnds() = runTest {
        val rig = Rig(this, mapOf(chrome to 15))
        rig.used = 52 * min
        rig.graceEnds[chrome] = 5 * min
        runCurrent()
        rig.watch.onFront(chrome)
        advanceTimeBy(5 * min - 1)
        runCurrent()
        assertEquals(emptyList<Blocked>(), rig.blocks)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(1, rig.blocks.size)
        assertEquals(1, rig.reads)
        rig.watch.release()
    }

    @Test fun leavingDuringGraceStopsTheTimer() = runTest {
        val rig = Rig(this, mapOf(chrome to 15))
        rig.used = 52 * min
        rig.graceEnds[chrome] = OPEN_GRACE_MIN * min
        runCurrent()
        rig.watch.onFront(chrome)
        advanceTimeBy(3 * min)
        rig.watch.onFront("launcher")
        val before = testScheduler.currentTime
        advanceUntilIdle()
        assertEquals(before, testScheduler.currentTime) // nothing left scheduled
        assertEquals(0, rig.reads)
        assertEquals(emptyList<Blocked>(), rig.blocks)
        assertEquals(emptyList<Pair<String, Long>>(), rig.warned)
        rig.watch.release()
    }

    @Test fun warnsOneMinuteBefore() = runTest {
        val rig = Rig(this, mapOf(chrome to 15))
        rig.used = 52 * min
        rig.graceEnds[chrome] = OPEN_GRACE_MIN * min
        runCurrent()
        rig.watch.onFront(chrome)
        advanceTimeBy(14 * min - 1)
        runCurrent()
        assertEquals(emptyList<Pair<String, Long>>(), rig.warned)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf(chrome to 14 * min), rig.warned)
        advanceUntilIdle()
        assertEquals(1, rig.warned.size)
        rig.watch.release()
    }

    @Test fun noWarnAfterLeaving() = runTest {
        val rig = Rig(this, mapOf(chrome to 15))
        rig.used = 52 * min
        rig.graceEnds[chrome] = OPEN_GRACE_MIN * min
        runCurrent()
        rig.watch.onFront(chrome)
        advanceTimeBy(10 * min)
        rig.watch.onFront("launcher")
        advanceUntilIdle()
        assertEquals(emptyList<Pair<String, Long>>(), rig.warned)
        rig.watch.release()
    }
}
