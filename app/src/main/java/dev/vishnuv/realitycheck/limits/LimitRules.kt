package dev.vishnuv.realitycheck.limits

// What to do about an app with a daily limit. Pure, so the rules are tested on the JVM.
const val MIN_LIMIT_MIN = 5
const val MAX_LIMIT_MIN = 720
const val DEFAULT_LIMIT_MIN = 30
val LIMIT_PRESETS_MIN = listOf(15, 30, 60, 120)

const val MIN_CHECK_MS = 1_000L

sealed interface Verdict {
    // no limit, no usage access or an exempt app: nothing to do
    data object Free : Verdict

    // the time is up
    data class Block(val usedMs: Long, val limitMinutes: Int) : Verdict

    // look again after this long
    data class CheckIn(val afterMs: Long) : Verdict
}

fun verdict(limitMinutes: Int?, usedMs: Long?, exempt: Boolean): Verdict {
    if (limitMinutes == null || usedMs == null || exempt) return Verdict.Free
    val limitMs = limitMinutes * 60_000L
    if (usedMs >= limitMs) return Verdict.Block(usedMs, limitMinutes)
    return Verdict.CheckIn(maxOf(limitMs - usedMs, MIN_CHECK_MS))
}

// 5 min steps below an hour, 15 min from an hour up
fun stepMinutes(value: Int, direction: Int): Int {
    val step = when {
        direction > 0 -> if (value >= 60) 15 else 5
        else -> if (value > 60) 15 else 5
    }
    return (value + step * direction.coerceIn(-1, 1)).coerceIn(MIN_LIMIT_MIN, MAX_LIMIT_MIN)
}

enum class Access { USAGE, ACCESSIBILITY }

// What a limit needs and doesn't have, in the order the screen asks for it
fun missingAccess(usageGranted: Boolean, accessibilityOn: Boolean): List<Access> = buildList {
    if (!usageGranted) add(Access.USAGE)
    if (!accessibilityOn) add(Access.ACCESSIBILITY)
}
