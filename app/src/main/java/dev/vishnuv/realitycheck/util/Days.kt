package dev.vishnuv.realitycheck.util

import java.util.Calendar

// Local midnight of the day containing millis
fun startOfDay(millis: Long): Long = Calendar.getInstance().apply {
    timeInMillis = millis
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

// Local midnight of the following day; 23 or 25 hours away across a DST change
fun nextDay(dayStart: Long): Long = Calendar.getInstance().apply {
    timeInMillis = dayStart
    add(Calendar.DAY_OF_MONTH, 1)
}.let { startOfDay(it.timeInMillis) }

// Local midnights of the [count] days ending with the day containing [now], oldest first
fun lastDays(now: Long, count: Int): List<Long> {
    val cal = Calendar.getInstance().apply { timeInMillis = startOfDay(now) }
    return List(count) {
        if (it > 0) cal.add(Calendar.DAY_OF_MONTH, -1)
        cal.timeInMillis
    }.reversed()
}
