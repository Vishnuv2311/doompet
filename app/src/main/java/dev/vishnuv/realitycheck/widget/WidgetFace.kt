package dev.vishnuv.realitycheck.widget

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.ui.home.Ending
import dev.vishnuv.realitycheck.ui.home.Today

/**
 * What the widget shows, from the same numbers as Home (Today): the stage line and reels watched.
 * Not watching wins over everything, so a widget never says "All good." for a
 * day nobody counted.
 */
data class WidgetFace(
    val name: String,
    val line: String,
    val health: String,
    // 0..1, how full the health bar is
    val healthLeft: Float,
    val dead: Boolean,
    val watching: Boolean,
    // Which still is drawn; a change means a new picture
    val stage: Int,
    val watched: Int,
    val limit: Int,
) {
    // Keep the true count beyond the limit, but the ring stops at one full circle.
    val watchedFraction: Float get() = if (watching) (watched.toFloat() / limit).coerceIn(0f, 1f) else 0f
    val overLimit: Boolean get() = watching && watched > limit
}

fun widgetFace(count: Int, limit: Int, name: String, watching: Boolean, notWatchingLine: String, ending: Ending = Ending.DIES): WidgetFace {
    val today = Today(count, limit, name, watching, ending)
    return WidgetFace(
        name = name,
        line = if (watching) today.status else notWatchingLine,
        health = if (today.dead) str(R.string.widget_face_back_at_midnight) else str(R.string.home_state_health_of, today.left, today.limit),
        healthLeft = if (today.dead) 0f else today.left.toFloat() / today.limit.coerceAtLeast(1),
        dead = today.dead,
        watching = watching,
        stage = today.stage,
        watched = count.coerceAtLeast(0),
        limit = today.limit.coerceAtLeast(1),
    )
}

/**
 * When a counted reel redraws the widget. A new stage or over-limit color redraws at once;
 * otherwise the numbers redraw at most once a [gapMs], and the last count of a burst is drawn when the gap
 * ends, so the widget always ends on the real count.
 */
class WidgetPace(private val gapMs: Long = 60_000) {
    private var lastStage = -1
    private var lastOverLimit = false
    private var lastDraw = Long.MIN_VALUE / 2
    private var pendingAt: Long? = null

    sealed interface Do {
        data object Now : Do
        data class At(val timeMs: Long) : Do
        data object Nothing : Do
    }

    @Synchronized
    fun onCount(stage: Int, nowMs: Long, overLimit: Boolean = false): Do {
        if (stage != lastStage || overLimit != lastOverLimit || nowMs - lastDraw >= gapMs) {
            lastStage = stage
            lastOverLimit = overLimit
            lastDraw = nowMs
            pendingAt = null
            return Do.Now
        }
        if (pendingAt != null) return Do.Nothing
        val at = lastDraw + gapMs
        pendingAt = at
        return Do.At(at)
    }

    // A full redraw from elsewhere (midnight, a new scene): counts from there
    @Synchronized
    fun drawn(stage: Int, nowMs: Long, overLimit: Boolean = false) {
        lastStage = stage
        lastOverLimit = overLimit
        lastDraw = nowMs
        pendingAt = null
    }
}
