package dev.vishnuv.realitycheck.doomscroll.service

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull

// Tree reads are binder calls served on the reel app's UI thread (~50 ms per read on Instagram, several
// dropped frames at 120 Hz). So read a single swipe only once it has settled, and while a video plays,
// which fires content changes nonstop, only every IDLE_INTERVAL_MS. Rapid flicking never settles, so a
// scroll burst longer than MAX_SETTLE_MS is read every MIN_INTERVAL_MS to keep counting and the pace exact.
class EvaluationPacer(private val now: () -> Long) {

    enum class Kind { SCROLL, WINDOW, CONTENT }

    private val wake = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    // Scrolls, window changes and pokes seen so far; content changes alone don't count
    private val changes = MutableStateFlow(0L)

    @Volatile
    private var latestPackage: String? = null

    @Volatile
    private var lastScrollAt: Long? = null

    @Volatile
    private var burstStartedAt = 0L

    fun onEvent(packageName: String, kind: Kind) {
        latestPackage = packageName
        if (kind == Kind.SCROLL) {
            val at = now()
            if (lastScrollAt.let { it == null || at - it >= SETTLE_MS }) burstStartedAt = at
            lastScrollAt = at
        }
        if (kind != Kind.CONTENT) changes.update { it + 1 }
        wake.tryEmit(Unit)
    }

    // Something the tree doesn't show changed (the block overlay): read again without waiting for the idle tick
    fun poke() {
        changes.update { it + 1 }
        wake.tryEmit(Unit)
    }

    suspend fun run(evaluate: suspend (String) -> Unit) {
        var seen = changes.value
        wake.collect {
            if (changes.value == seen) {
                withTimeoutOrNull(IDLE_INTERVAL_MS - MIN_INTERVAL_MS) { changes.first { it != seen } }
            }
            awaitSettled()
            seen = changes.value
            latestPackage?.let { evaluate(it) }
            delay(MIN_INTERVAL_MS)
        }
    }

    private suspend fun awaitSettled() {
        while (true) {
            val quietFor = lastScrollAt?.let { now() - it } ?: return
            val wait = minOf(SETTLE_MS - quietFor, MAX_SETTLE_MS - (now() - burstStartedAt))
            if (wait <= 0) return
            delay(wait)
        }
    }

    companion object {
        const val MIN_INTERVAL_MS = 300L
        const val IDLE_INTERVAL_MS = 1_500L
        // Instagram's snap after a fling fires scroll events throughout; wait until they stop
        const val SETTLE_MS = 250L
        // Longer than one swipe and its snap: the user is flicking reel after reel
        const val MAX_SETTLE_MS = 800L
    }
}
