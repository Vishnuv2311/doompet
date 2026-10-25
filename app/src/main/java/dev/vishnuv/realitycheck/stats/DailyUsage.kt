package dev.vishnuv.realitycheck.stats

import dev.vishnuv.realitycheck.service.ForegroundUsageTracker
import dev.vishnuv.realitycheck.util.nextDay
import dev.vishnuv.realitycheck.util.startOfDay

data class UsageEvent(val type: Int, val packageName: String, val className: String?, val time: Long)

/**
 * Splits time-ordered UsageEvents into foreground time per app per local day, keyed by local midnight.
 * A session open at midnight is split between the two days; the last day is cut off at [to].
 * A session already open at [from] is invisible, so callers should treat the first day as partial.
 */
fun dailyUsage(events: Sequence<UsageEvent>, from: Long, to: Long): Map<Long, Map<String, Long>> {
    val result = LinkedHashMap<Long, Map<String, Long>>()
    val tracker = ForegroundUsageTracker()
    var day = startOfDay(from)
    var next = nextDay(day)
    tracker.startDay(day)

    fun closeDaysUpTo(time: Long) {
        while (time >= next) {
            result[day] = tracker.snapshot(next)
            day = next
            next = nextDay(day)
            tracker.startDay(day)
        }
    }

    for (e in events) {
        if (e.time >= to) break
        closeDaysUpTo(e.time)
        tracker.onEvent(e.type, e.packageName, e.className, e.time)
    }
    closeDaysUpTo(to)
    if (to > day) result[day] = tracker.snapshot(to)
    return result
}
