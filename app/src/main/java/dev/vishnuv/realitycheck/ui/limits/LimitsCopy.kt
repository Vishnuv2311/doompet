package dev.vishnuv.realitycheck.ui.limits

import dev.vishnuv.realitycheck.limits.Access
import dev.vishnuv.realitycheck.limits.OPEN_GRACE_MIN

// The words and the list order of the Limits screens. Pure, so the copy is tested on the JVM.
data class AppRow(val packageName: String, val label: String, val usedMs: Long?, val limitMinutes: Int?)

enum class Sort { TIME, NAME }

data class Arranged(val limited: List<AppRow>, val others: List<AppRow>)

fun arrange(rows: List<AppRow>, query: String, sort: Sort): Arranged {
    val q = query.trim()
    val shown = if (q.isEmpty()) rows else rows.filter {
        it.label.contains(q, ignoreCase = true) || it.packageName.contains(q, ignoreCase = true)
    }
    val byName = compareBy<AppRow, String>(String.CASE_INSENSITIVE_ORDER) { it.label }
    val order = if (sort == Sort.TIME && rows.any { it.usedMs != null }) {
        compareByDescending<AppRow> { it.usedMs ?: -1L }.then(byName)
    } else {
        byName
    }
    val (limited, others) = shown.sortedWith(order).partition { it.limitMinutes != null }
    return Arranged(limited, others)
}

fun sortLabel(sort: Sort, usageKnown: Boolean): String =
    if (sort == Sort.TIME && usageKnown) "By time today" else "By name"

fun formatMinutes(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0 -> "${m}m"
        m == 0 -> "${h}h"
        else -> "${h}h ${m}m"
    }
}

fun formatDuration(ms: Long): String = formatMinutes((ms.coerceAtLeast(0) / 60_000L).toInt())

fun cardLine(usedMs: Long?, limitMinutes: Int): String = when {
    usedMs == null -> "Limit ${formatMinutes(limitMinutes)}"
    usedMs >= limitMinutes * 60_000L -> "Closed till midnight"
    else -> "${formatDuration(usedMs)} of ${formatMinutes(limitMinutes)}"
}

fun rowLine(usedMs: Long?): String? = when {
    usedMs == null -> null
    usedMs <= 0L -> "Not opened today"
    usedMs < 60_000L -> "Under 1m today"
    else -> "${formatDuration(usedMs)} today"
}

fun limitHelper(app: String, minutes: Int, usedMs: Long?): String =
    if (usedMs != null && usedMs >= minutes * 60_000L) {
        "$app has had ${formatDuration(usedMs)} today, so it closes the next time it opens."
    } else {
        "At ${formatMinutes(minutes)} $app closes until midnight."
    }

// The used time stops at the limit, so the screen never reads "47m of 45m"
fun blockLine(usedMs: Long, limitMinutes: Int): String {
    val used = minOf(usedMs, limitMinutes * 60_000L)
    return "${formatDuration(used)} of ${formatMinutes(limitMinutes)}. It opens again at midnight."
}

// The block screen's Open pill: a countdown, then how long the app opens for. [last] is the day's last open.
fun openLabel(secondsLeft: Int, last: Boolean = false): String = when {
    secondsLeft > 0 -> "Open in ${secondsLeft}s"
    last -> "Open for $OPEN_GRACE_MIN minutes, last one today"
    else -> "Open for $OPEN_GRACE_MIN minutes"
}

fun pausedLine(reason: Access): String = when (reason) {
    Access.USAGE -> "Limits are paused. DoomPet can't see app time without usage access."
    Access.ACCESSIBILITY -> "Limits are paused. They need Accessibility."
}
