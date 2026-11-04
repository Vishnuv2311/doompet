package dev.vishnuv.realitycheck.scene

import kotlin.math.hypot

// Reads one finger on the victim: tap, double-tap, long press or drag. Positions are raw screen pixels, because
// the window moves under the finger; android.view.GestureDetector reads window-relative ones. Pure Kotlin with
// times in ms. The caller runs tick when nextDeadline comes.
class VictimGestures(
    private val slopPx: Float,
    private val doubleTapMs: Long,
    private val longPressMs: Long,
    private val listener: Listener,
) {
    interface Listener {
        fun poke()
        fun resize()
        fun open()
        fun dragStart()

        // The total offset from where the finger went down
        fun dragBy(dx: Float, dy: Float)
        fun drop()
    }

    private enum class State { IDLE, PRESSED, DRAGGING, HELD }

    private var state = State.IDLE
    private var startX = 0f
    private var startY = 0f
    private var secondPress = false
    // The first tap is waiting to see if a second one comes; it pokes at this time
    private var tapAt: Long? = null
    private var longAt: Long? = null

    // When tick must run next; null when nothing is waiting
    val nextDeadline: Long? get() = longAt ?: tapAt

    fun down(x: Float, y: Float, now: Long) {
        // A tap whose wait is over but whose tick hasn't run yet counts first
        tick(now)
        secondPress = tapAt != null
        tapAt = null
        state = State.PRESSED
        startX = x
        startY = y
        longAt = now + longPressMs
    }

    fun move(x: Float, y: Float) {
        val dx = x - startX
        val dy = y - startY
        if (state == State.PRESSED && hypot(dx, dy) > slopPx) {
            state = State.DRAGGING
            longAt = null
            listener.dragStart()
        }
        if (state == State.DRAGGING) listener.dragBy(dx, dy)
    }

    fun up(now: Long) {
        when (state) {
            State.PRESSED ->
                if (secondPress) listener.resize() else tapAt = now + doubleTapMs
            State.DRAGGING -> listener.drop()
            State.HELD, State.IDLE -> Unit
        }
        state = State.IDLE
        longAt = null
    }

    // Nothing fires from a press that never finished; a drag still drops where it is
    fun cancel() {
        if (state == State.DRAGGING) listener.drop()
        state = State.IDLE
        longAt = null
        tapAt = null
    }

    fun tick(now: Long) {
        longAt?.let {
            if (now >= it) {
                longAt = null
                state = State.HELD
                listener.open()
            }
        }
        tapAt?.let {
            if (now >= it) {
                tapAt = null
                listener.poke()
            }
        }
    }
}
