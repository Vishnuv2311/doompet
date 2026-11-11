package dev.vishnuv.realitycheck.ui.home

import java.time.LocalDate

/**
 * Whether the pet hops and says "Made it through yesterday." now: the first Home of a day after a day it survived
 * (counted, and under that day's limit), while it is alive (owner's pick B, 2026-11-11). It is Home's mark of a
 * good day and stands by itself: it shows whether or not a review ask follows, and never asks anything, because
 * Play forbids a question before its review card.
 */
fun goodMorningDue(
    onboarded: Boolean,
    today: LocalDate,
    lastShown: LocalDate?,
    yesterdayCount: Int,
    yesterdayLimit: Int,
    deadNow: Boolean,
): Boolean {
    if (!onboarded || deadNow) return false
    if (lastShown != null && !lastShown.isBefore(today)) return false
    return yesterdayCount in 1 until yesterdayLimit
}
