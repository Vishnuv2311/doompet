package dev.vishnuv.realitycheck.ui.onboarding

import java.time.LocalDate

const val REVIEW_AFTER_DAYS = 3L

/**
 * Whether to ask for a Play review now: once ever, from day 4 on, after a day the pet survived
 * (used, under the limit), and only while the pet is alive and the service is watching.
 */
fun reviewDue(
    firstDay: LocalDate?,
    today: LocalDate,
    yesterdayCount: Int,
    limit: Int,
    deadNow: Boolean,
    watching: Boolean,
    asked: Boolean,
): Boolean =
    !asked &&
        firstDay != null &&
        !today.isBefore(firstDay.plusDays(REVIEW_AFTER_DAYS)) &&
        yesterdayCount in 1 until limit &&
        !deadNow &&
        watching
