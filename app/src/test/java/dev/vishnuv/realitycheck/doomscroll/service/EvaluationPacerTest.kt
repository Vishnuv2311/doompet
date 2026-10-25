package dev.vishnuv.realitycheck.doomscroll.service

import dev.vishnuv.realitycheck.doomscroll.service.EvaluationPacer.Kind
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EvaluationPacerTest {

    private class Harness(scope: TestScope) {
        val pacer = EvaluationPacer { scope.testScheduler.currentTime }
        val evaluated = mutableListOf<Pair<Long, String>>()

        init {
            scope.backgroundScope.launch {
                pacer.run { evaluated += scope.testScheduler.currentTime to it }
            }
            scope.runCurrent()
        }
    }

    // Fires an event every intervalMs for durationMs, like a playing video or a swipe
    private fun TestScope.stream(pacer: EvaluationPacer, kind: Kind, durationMs: Long, intervalMs: Long = 50, pkg: String = IG) {
        var elapsed = 0L
        while (elapsed < durationMs) {
            pacer.onEvent(pkg, kind)
            advanceTimeBy(intervalMs)
            runCurrent()
            elapsed += intervalMs
        }
    }

    @Test
    fun `window change is evaluated at once`() = runTest {
        val h = Harness(this)
        h.pacer.onEvent(IG, Kind.WINDOW)
        runCurrent()
        assertEquals(listOf(0L to IG), h.evaluated)
    }

    @Test
    fun `a playing video is only read every idle interval`() = runTest {
        val h = Harness(this)
        stream(h.pacer, Kind.CONTENT, durationMs = 6_000)
        // 6 s of nonstop content changes: one read per idle interval, not one per throttle tick
        assertEquals(6_000 / EvaluationPacer.IDLE_INTERVAL_MS, h.evaluated.size.toLong())
    }

    @Test
    fun `nothing is read while a swipe is in flight`() = runTest {
        val h = Harness(this)
        stream(h.pacer, Kind.SCROLL, durationMs = 600)
        assertEquals(emptyList<Pair<Long, String>>(), h.evaluated)
        advanceTimeBy(EvaluationPacer.SETTLE_MS)
        runCurrent()
        assertEquals(1, h.evaluated.size)
    }

    @Test
    fun `rapid flicking is read at the minimum interval so every reel counts`() = runTest {
        val h = Harness(this)
        // Back-to-back flicks never leave the feed quiet for SETTLE_MS
        stream(h.pacer, Kind.SCROLL, durationMs = 4_000)
        val gaps = h.evaluated.map { it.first }.zipWithNext { a, b -> b - a }
        assertEquals(EvaluationPacer.MAX_SETTLE_MS, h.evaluated.first().first)
        assert(gaps.size >= 5) { "only ${h.evaluated.size} reads" }
        assert(gaps.all { it <= EvaluationPacer.MIN_INTERVAL_MS + 50 }) { "gaps $gaps" }
    }

    @Test
    fun `a new swipe after a quiet moment waits to settle again`() = runTest {
        val h = Harness(this)
        stream(h.pacer, Kind.SCROLL, durationMs = 2_000)
        advanceTimeBy(1_000)
        runCurrent()
        val before = h.evaluated.size
        val swipeStart = currentTime
        stream(h.pacer, Kind.SCROLL, durationMs = 500)
        advanceTimeBy(EvaluationPacer.SETTLE_MS)
        runCurrent()
        val reads = h.evaluated.drop(before).map { it.first }
        assertEquals(listOf(swipeStart + 450 + EvaluationPacer.SETTLE_MS), reads)
    }

    @Test
    fun `a swipe during a playing video is read soon after it settles`() = runTest {
        val h = Harness(this)
        h.pacer.onEvent(IG, Kind.WINDOW)
        runCurrent()
        stream(h.pacer, Kind.CONTENT, durationMs = 400)
        val swipeStart = currentTime
        stream(h.pacer, Kind.SCROLL, durationMs = 300)
        val swipeEnd = currentTime
        stream(h.pacer, Kind.CONTENT, durationMs = 600)
        val afterSwipe = h.evaluated.map { it.first }.filter { it >= swipeStart }
        // Read once the swipe is quiet for SETTLE_MS, without waiting for the idle tick
        assertEquals(1, afterSwipe.size)
        val readAt = afterSwipe.single()
        assert(readAt >= swipeEnd - 50 + EvaluationPacer.SETTLE_MS) { "read at $readAt, swipe ended $swipeEnd" }
        assert(readAt <= swipeEnd + EvaluationPacer.SETTLE_MS) { "read at $readAt, swipe ended $swipeEnd" }
    }

    @Test
    fun `poke re-reads without waiting for the idle tick`() = runTest {
        val h = Harness(this)
        h.pacer.onEvent(IG, Kind.WINDOW)
        runCurrent()
        advanceTimeBy(EvaluationPacer.MIN_INTERVAL_MS)
        runCurrent()
        h.pacer.poke()
        runCurrent()
        assertEquals(2, h.evaluated.size)
    }

    @Test
    fun `reads the latest package`() = runTest {
        val h = Harness(this)
        h.pacer.onEvent(IG, Kind.CONTENT)
        h.pacer.onEvent(LAUNCHER, Kind.WINDOW)
        runCurrent()
        assertEquals(listOf(0L to LAUNCHER), h.evaluated)
    }

    @Test
    fun `poke before any event reads nothing`() = runTest {
        val h = Harness(this)
        h.pacer.poke()
        advanceTimeBy(EvaluationPacer.IDLE_INTERVAL_MS * 2)
        runCurrent()
        assertEquals(emptyList<Pair<Long, String>>(), h.evaluated)
    }

    private companion object {
        const val IG = "com.instagram.android"
        const val LAUNCHER = "com.google.android.apps.nexuslauncher"
    }
}
