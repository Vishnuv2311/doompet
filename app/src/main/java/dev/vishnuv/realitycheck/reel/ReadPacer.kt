package dev.vishnuv.realitycheck.reel

enum class UiEvent { SWIPE, CONTENT }

// Decides when to read the reel app's tree. Each read is served on the reel app's UI thread, so reading
// on every event makes its scrolling janky: a swipe is read once it settles, or after maxWaitMs if the
// scrolling never settles (a reel flicked past counts too), a playing video (constant content changes) at
// most every steadyMs.
class ReadPacer(private val settleMs: Long = 400, private val steadyMs: Long = 1500, private val maxWaitMs: Long = 500) {
    var due: Long? = null
        private set
    private var lastRead = Long.MIN_VALUE / 2
    private var firstSwipe: Long? = null

    // Returns when the next read is due
    fun onEvent(event: UiEvent, now: Long): Long? {
        due = when (event) {
            UiEvent.SWIPE -> {
                val first = firstSwipe ?: now
                firstSwipe = first
                minOf(now + settleMs, first + maxWaitMs)
            }
            UiEvent.CONTENT -> due ?: maxOf(now, lastRead + steadyMs)
        }
        return due
    }

    fun onRead(now: Long) {
        lastRead = now
        due = null
        firstSwipe = null
    }

    fun cancel() {
        due = null
        firstSwipe = null
    }
}
