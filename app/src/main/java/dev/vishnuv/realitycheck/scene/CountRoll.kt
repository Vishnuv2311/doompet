package dev.vishnuv.realitycheck.scene

import kotlin.math.min

const val ROLL_MS = 400L
const val BUMP_PEAK = 1.15f

// The digit fromRight places from the right; -1 past the number's length (0 has one digit)
fun digitAt(n: Int, fromRight: Int): Int {
    var rest = n
    repeat(fromRight) { rest /= 10 }
    return if (fromRight > 0 && rest == 0) -1 else rest % 10
}

private fun digitCount(n: Int): Int {
    var count = 1
    var rest = n / 10
    while (rest > 0) {
        count++
        rest /= 10
    }
    return count
}

// The count under the victim: what it shows and how it moves. It goes up when a throw lands, rolling and
// bumping, or at once with no motion. Pure Kotlin with times in ms; a frame allocates nothing.
class CountRoll {
    // What the number is rolling to, or shows
    var shown = 0
        private set
    // What it rolls from
    var from = 0
        private set
    // 0..1 eased; 1 at rest
    var progress = 1f
        private set
    var rolling = false
        private set
    // The capsule's bump, 1 at rest
    var scale = 1f
        private set
    // 0 under the limit .. 1 from it on; fades across the roll when crossing
    var over = 0f
        private set
    // The capsule's width in digit cells, from's length to shown's across the roll
    var digitsWide = 1f
        private set

    private var limit = 1
    // The latest reel counted: a landing never shows more
    private var newest = 0
    private var overFrom = 0f
    private var startAt = 0L

    // No motion: a show, or a limit change
    fun set(count: Int, limit: Int) {
        newest = count
        place(count, limit)
    }

    // A reel was counted. Counts only rise within a day, so a lower one is a new day.
    fun hit(count: Int, limit: Int) {
        if (count < shown) set(count, limit) else newest = count
    }

    // A throw landed, or the victim otherwise reached this count. A late shot can't lower the number, and
    // yesterday's can't raise a new day's.
    fun landed(count: Int, limit: Int, animated: Boolean, now: Long) {
        val to = min(count, newest)
        if (to <= shown) return
        if (!animated) return place(to, limit)
        from = shown
        shown = to
        this.limit = limit
        overFrom = over
        startAt = now
        rolling = true
        progress = 0f
        scale = 1f
        digitsWide = digitCount(from).toFloat()
    }

    fun advance(now: Long) {
        if (!rolling) return
        val t = ((now - startAt).toFloat() / ROLL_MS).coerceIn(0f, 1f)
        if (t >= 1f) return finish()
        progress = 1 - (1 - t) * (1 - t)
        // Up over the first third, back down over the rest
        val bump = if (t < BUMP_TOP) t / BUMP_TOP else (1 - t) / (1 - BUMP_TOP)
        scale = 1 + (BUMP_PEAK - 1) * bump
        over = overFrom + (overFor(shown, limit) - overFrom) * progress
        digitsWide = digitCount(from) + (digitCount(shown) - digitCount(from)) * progress
    }

    fun finish() = place(shown, limit)

    private fun place(count: Int, limit: Int) {
        shown = count
        from = count
        this.limit = limit
        rolling = false
        progress = 1f
        scale = 1f
        over = overFor(count, limit)
        digitsWide = digitCount(count).toFloat()
    }

    private fun overFor(count: Int, limit: Int) = if (count >= limit) 1f else 0f

    private companion object {
        const val BUMP_TOP = 1f / 3
    }
}
