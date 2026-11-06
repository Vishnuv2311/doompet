package dev.vishnuv.realitycheck.ui.onboarding

import java.time.LocalDate

// When the user is pleased with the app: the only times Play's review sheet is asked for
enum class HappyMoment {
    // Home, after yesterday's pet survived (used, under the limit)
    SURVIVED_DAY,
    // A scene they made (Our AI or Your AI) has just been put to use
    SCENE_MADE,
    // A market scene has just been put to use
    MARKET_SCENE,
}

const val REVIEW_AFTER_DAYS = 3L
const val REVIEW_GAP_DAYS = 30L
const val MAX_REVIEW_ASKS = 3

// How often the sheet was asked for, and the day of the last ask (null: never, or before the day was kept)
data class ReviewHistory(val asks: Int, val lastAsked: LocalDate?)

/**
 * Whether to ask for a Play review now. Never before onboarding ends, at most [MAX_REVIEW_ASKS] times ever, and
 * [REVIEW_GAP_DAYS] apart. A survived day counts from day 4 on and only while the pet is alive and the service
 * is watching; a scene made or taken from the market counts at once.
 */
fun reviewDue(
    moment: HappyMoment,
    firstDay: LocalDate?,
    today: LocalDate,
    history: ReviewHistory,
    yesterdayCount: Int,
    limit: Int,
    deadNow: Boolean,
    watching: Boolean,
): Boolean {
    if (firstDay == null || history.asks >= MAX_REVIEW_ASKS) return false
    val last = history.lastAsked
    if (last != null && today.isBefore(last.plusDays(REVIEW_GAP_DAYS))) return false
    return when (moment) {
        HappyMoment.SURVIVED_DAY ->
            !today.isBefore(firstDay.plusDays(REVIEW_AFTER_DAYS)) &&
                yesterdayCount in 1 until limit &&
                !deadNow &&
                watching
        HappyMoment.SCENE_MADE, HappyMoment.MARKET_SCENE -> true
    }
}
