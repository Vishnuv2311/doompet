package dev.vishnuv.realitycheck.ui.home

import dev.vishnuv.realitycheck.data.SettingsRepository

// The home's words and numbers, kept out of the composables so they can be tested on the JVM

// The pill under the status: the count can be real while nothing is being watched, so the warning goes here
fun watchingLabel(today: Today): String =
    if (today.watching) "Watching Instagram and YouTube" else "Not watching. Turn on in Accessibility"

// "5h 14m", or "9m" under an hour. Part of a minute counts as one, so it never reads 0m before midnight.
fun durationText(millis: Long): String {
    val minutes = (millis.coerceAtLeast(0) + MINUTE_MS - 1) / MINUTE_MS
    val h = minutes / 60
    val m = minutes % 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}

fun backAtMidnight(untilMidnight: Long): String = "Back at midnight, in ${durationText(untilMidnight)}"

fun healthLabel(today: Today): String = "Health ${today.left} of ${today.limit}"

// One press of the limit sheet's − or +, within what the settings store
fun stepLimit(value: Int, direction: Int): Int =
    (value + direction * LIMIT_STEP).coerceIn(SettingsRepository.MIN_LIMIT, SettingsRepository.MAX_LIMIT)

// Alive, the sheet opens on today's limit. Dead, it opens past today's count, so saving brings the pet back.
fun limitSheetStart(today: Today): Int {
    if (!today.dead) return today.limit
    val past = (today.count + 10 + LIMIT_STEP - 1) / LIMIT_STEP * LIMIT_STEP
    return past.coerceIn(SettingsRepository.MIN_LIMIT, SettingsRepository.MAX_LIMIT)
}

val LIMIT_PRESETS = listOf(15, 30, 50, 100)

private const val LIMIT_STEP = 5
private const val MINUTE_MS = 60_000L
