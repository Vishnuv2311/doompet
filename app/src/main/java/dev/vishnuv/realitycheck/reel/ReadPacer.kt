package dev.vishnuv.realitycheck.reel

enum class UiEvent { SWIPE, CONTENT }

// Decides when to read the reel app's tree. Each read is served on the reel app's UI thread, so reading
// on every event makes its scrolling janky: a swipe is read once it settles, a playing video (constant
// content changes) at most every steadyMs.
class ReadPacer(private val settleMs: Long = 400, private val steadyMs: Long = 1500) {
    var due: Long? = null
        private set
    private var lastRead = Long.MIN_VALUE / 2

    // Returns when the next read is due
    fun onEvent(event: UiEvent, now: Long): Long? {
        due = when (event) {
            UiEvent.SWIPE -> now + settleMs
            UiEvent.CONTENT -> due ?: maxOf(now, lastRead + steadyMs)
        }
        return due
    }

    fun onRead(now: Long) {
        lastRead = now
        due = null
    }

    fun cancel() {
        due = null
    }
}
