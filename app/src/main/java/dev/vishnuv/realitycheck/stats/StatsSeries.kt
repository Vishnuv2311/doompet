package dev.vishnuv.realitycheck.stats

enum class StatsRange(val days: Int) { WEEK(7), MONTH(30) }

/** One value per day in [days] (oldest first), summing every row that falls on it; empty days are 0. */
fun <T> dailySeries(days: List<Long>, rows: List<T>, day: (T) -> Long, value: (T) -> Long): List<Long> {
    val byDay = rows.groupBy(day)
    return days.map { d -> byDay[d]?.sumOf(value) ?: 0L }
}

/** Rounds [max] up to 1, 2, 2.5 or 5 times a power of ten, so the axis has round gridlines. */
fun niceCeiling(max: Float): Float {
    if (max <= 0f) return 1f
    var magnitude = 1f
    while (magnitude * 10 < max) magnitude *= 10
    while (magnitude > max) magnitude /= 10
    return listOf(1f, 2f, 2.5f, 5f, 10f).first { it * magnitude >= max } * magnitude
}
