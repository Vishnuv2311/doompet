package dev.vishnuv.realitycheck.ui.limits

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str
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
    if (sort == Sort.TIME && usageKnown) str(R.string.limits_copy_by_time_today) else str(R.string.limits_copy_by_name)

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
    usedMs >= limitMinutes * 60_000L -> str(R.string.limits_copy_closed_till_midnight)
    else -> "${formatDuration(usedMs)} of ${formatMinutes(limitMinutes)}"
}

fun rowLine(usedMs: Long?): String? = when {
    usedMs == null -> null
    usedMs <= 0L -> str(R.string.limits_copy_not_opened_today)
    usedMs < 60_000L -> str(R.string.limits_copy_under_1m_today)
    else -> "${formatDuration(usedMs)} today"
}

fun limitHelper(app: String, minutes: Int, usedMs: Long?): String =
    if (usedMs != null && usedMs >= minutes * 60_000L) {
        str(R.string.limits_copy_has_had_today_so_it, app, formatDuration(usedMs))
    } else {
        str(R.string.limits_copy_at_closes_until_midnight, formatMinutes(minutes), app)
    }

// The used time stops at the limit, so the screen never reads "47m of 45m"
fun blockLine(usedMs: Long, limitMinutes: Int): String {
    val used = minOf(usedMs, limitMinutes * 60_000L)
    return str(R.string.limits_copy_of_it_opens_again_at, formatDuration(used), formatMinutes(limitMinutes))
}

// The block screen's Open pill: a countdown, then how long the app opens for. [last] is the day's last open.
fun openLabel(secondsLeft: Int, last: Boolean = false): String = when {
    secondsLeft > 0 -> str(R.string.block_editor_open_in_s, secondsLeft)
    last -> str(R.string.limits_copy_open_for_minutes_last_one, OPEN_GRACE_MIN)
    else -> str(R.string.limits_copy_open_for_minutes, OPEN_GRACE_MIN)
}

fun pausedLine(reason: Access): String = when (reason) {
    Access.USAGE -> str(R.string.limits_copy_limits_are_paused_doompet_can)
    Access.ACCESSIBILITY -> str(R.string.limits_copy_limits_are_paused_they_need)
}
