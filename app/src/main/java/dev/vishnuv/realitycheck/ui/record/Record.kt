package dev.vishnuv.realitycheck.ui.record

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.data.AppCount
import dev.vishnuv.realitycheck.data.ReelDay
import dev.vishnuv.realitycheck.ui.home.appLabel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

const val RECORD_DAYS = 28
const val WEEK_DAYS = 7

// One cell of the record: a local day, its reels, the limit that was set that day.
// `watched` is set by `record`: the service saw a reel app or the day has reels; today always counts.
data class RecordDay(
    val date: LocalDate,
    val count: Int,
    val limit: Int,
    val tracked: Boolean,
    val isToday: Boolean,
    val watched: Boolean,
) {
    val dead: Boolean get() = tracked && count >= limit.coerceAtLeast(1)

    // A quiet day with no sign the service was watching says nothing about the pet
    val notWatching: Boolean get() = tracked && !isToday && !watched

    // Today is judged only when it is already lost; it can still go either way
    val decided: Boolean get() = tracked && !notWatching && (!isToday || dead)
    val survived: Boolean get() = decided && !dead
}

// What a cell is; plan 3's StillKind says which art to draw
enum class FaceKind { UNTRACKED, NOT_WATCHING, ALIVE, DEAD }

fun faceKindOf(d: RecordDay): FaceKind = when {
    !d.tracked -> FaceKind.UNTRACKED
    d.notWatching -> FaceKind.NOT_WATCHING
    d.dead -> FaceKind.DEAD
    else -> FaceKind.ALIVE
}

// The day's count in a pill on its tile: none on a day that says nothing, red once the limit was reached,
// dark for today while it can still go either way
enum class CountBadge { NONE, PLAIN, TODAY, OVER }

fun countBadgeOf(d: RecordDay): CountBadge = when {
    !d.tracked || d.notWatching -> CountBadge.NONE
    d.dead -> CountBadge.OVER
    d.isToday -> CountBadge.TODAY
    else -> CountBadge.PLAIN
}

// `days` is oldest first and ends today; `perApp` is the last 7 days, most reels first
data class Record(val days: List<RecordDay>, val perApp: List<AppCount>, val todayLimit: Int) {
    val week: List<RecordDay> get() = days.takeLast(WEEK_DAYS)
    val survived: Int get() = days.count { it.survived }
    val decided: Int get() = days.count { it.decided }
    val notWatching: Int get() = days.count { it.notWatching }

    // Only a dead day ends a run; days that say nothing (not watching, untracked, today still going) are passed over
    val longestSurvival: Int
        get() {
            var run = 0
            var best = 0
            for (d in days) {
                if (d.dead) run = 0
                else if (d.survived) {
                    run++
                    if (run > best) best = run
                }
            }
            return best
        }

    val weekTotal: Int get() = week.sumOf { it.count }

    val weekAverage: Int
        get() {
            val counted = week.filter { it.tracked && it.watched }
            if (counted.isEmpty()) return 0
            return (counted.sumOf { it.count }.toDouble() / counted.size).roundToInt()
        }

    // The latest day wins a tie
    val worst: RecordDay?
        get() = week.filter { it.count > 0 }.maxWithOrNull(compareBy({ it.count }, { it.date }))

    val offender: String? get() = perApp.firstOrNull()?.packageName
}

// A day is tracked from `firstDay` on, and today always is. Rows and watch days after `today` are ignored.
fun record(
    today: LocalDate,
    rows: List<ReelDay>,
    watchDays: Set<String>,
    firstDay: String?,
    limitOn: (LocalDate) -> Int,
    days: Int = RECORD_DAYS,
): Record {
    val todayIso = today.toString()
    val counts = HashMap<String, Int>()
    for (r in rows) if (r.day <= todayIso) counts[r.day] = (counts[r.day] ?: 0) + r.count
    val cells = (0 until days).map { i ->
        val date = today.minusDays((days - 1 - i).toLong())
        val iso = date.toString()
        val count = counts[iso] ?: 0
        val isToday = date == today
        RecordDay(
            date = date,
            count = count,
            limit = limitOn(date),
            tracked = isToday || (firstDay != null && iso >= firstDay),
            isToday = isToday,
            watched = isToday || count > 0 || iso in watchDays,
        )
    }
    val weekStart = today.minusDays((WEEK_DAYS - 1).toLong()).toString()
    val perApp = rows
        .filter { it.day in weekStart..todayIso }
        .groupBy { it.packageName }
        .map { (pkg, list) -> AppCount(pkg, list.sumOf { it.count }) }
        .filter { it.count > 0 }
        .sortedWith(compareBy({ -it.count }, { appLabel(it.packageName) }))
    return Record(cells, perApp, limitOn(today))
}

private fun plural(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"

fun daysLabel(n: Int): String = plural(n, "day", "days")

fun survivedLine(r: Record): String =
    if (r.decided == 0) str(R.string.record_today_is_day_one) else str(R.string.record_survived_of, r.survived, daysLabel(r.decided))

fun notWatchingLegend(r: Record): String? = if (r.notWatching > 0) str(R.string.record_greyed_days_not_watching) else null

fun weekLine(r: Record, locale: Locale = Locale.getDefault()): String {
    val worst = r.worst ?: return str(R.string.record_no_reels_this_week)
    val name = if (worst.isToday) "today" else worst.date.format(DateTimeFormatter.ofPattern("EEE", locale))
    return str(R.string.record_a_day_on_average_worst, r.weekAverage, name, worst.count)
}

fun offenderLabel(r: Record): String = r.offender?.let(::appLabel) ?: str(R.string.record_none_yet)

fun dayDescription(d: RecordDay, locale: Locale = Locale.getDefault()): String {
    if (d.isToday) return "Today, ${plural(d.count, "reel", "reels")} so far"
    val name = d.date.format(DateTimeFormatter.ofPattern(str(R.string.record_eee_d_mmm), locale))
    return when {
        !d.tracked -> str(R.string.record_not_tracked_yet, name)
        d.notWatching -> str(R.string.record_not_watching, name)
        d.dead -> "$name, ${plural(d.count, "reel", "reels")}, didn't make it"
        else -> "$name, ${plural(d.count, "reel", "reels")}, survived"
    }
}

fun feedLabel(packageName: String): String = when (packageName) {
    "com.instagram.android" -> str(R.string.record_instagram_reels)
    "com.google.android.youtube", "app.revanced.android.youtube" -> str(R.string.record_youtube_shorts)
    "com.snapchat.android" -> str(R.string.record_snapchat_spotlight)
    "com.facebook.katana" -> str(R.string.record_facebook_reels)
    "com.instagram.lite" -> str(R.string.record_instagram_lite_reels)
    "com.facebook.lite" -> str(R.string.record_facebook_lite_reels)
    "com.google.android.apps.youtube.kids" -> str(R.string.record_youtube_kids_shorts)
    else -> appLabel(packageName)
}
