package dev.vishnuv.realitycheck.notes

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.ui.home.Ending
import dev.vishnuv.realitycheck.ui.home.Today
import dev.vishnuv.realitycheck.util.Txt
import dev.vishnuv.realitycheck.util.plural
import dev.vishnuv.realitycheck.util.txt
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime

// What the pet's notes say and when, in its deadpan voice. Pure, so it's JVM-tested; the words are in
// strings_notes.xml.

data class MorningNote(val title: Txt, val body: Txt, val survived: Boolean)

// Yesterday, judged by yesterday's own limit. Only sent for a day the service was watching.
fun morningNote(name: String, count: Int, limit: Int): MorningNote =
    if (count < limit) {
        // "0 of 1 reel": the plural follows the limit
        MorningNote(txt(R.string.note_morning_survived_title, name), plural(R.plurals.note_morning_survived_body, limit, count), survived = true)
    } else {
        MorningNote(txt(R.string.note_morning_rough_title, name), plural(R.plurals.note_morning_rough_body, count, limit), survived = false)
    }

const val MORNING_HOUR = 9

// How long until the next 9:00 local time (tomorrow's when it's 9:00 or later), DST included
fun untilNextMorning(now: ZonedDateTime, hour: Int = MORNING_HOUR): Duration {
    var next = now.with(LocalTime.of(hour, 0))
    if (!next.isAfter(now)) next = now.toLocalDate().plusDays(1).atTime(hour, 0).atZone(now.zone)
    return Duration.between(now, next)
}

enum class HeadsUp { FEW_LEFT, LAST }

data class HeadsUpNote(val title: Txt, val body: Txt)

// How many reels left the first heads-up comes at: 10 for an ordinary limit, fewer for a small one, so it never
// lands in the first half of the day's reels. None below 10: the last-reel note is enough.
fun fewLeftAt(limit: Int): Int? = when {
    limit >= 30 -> 10
    limit >= 10 -> 5
    else -> null
}

// The reel just counted brings the day to [count]. Each fires on one exact count, so once a day.
fun headsUpFor(count: Int, limit: Int): HeadsUp? = when {
    limit >= 2 && count == limit - 1 -> HeadsUp.LAST
    fewLeftAt(limit)?.let { count == limit - it } == true -> HeadsUp.FEW_LEFT
    else -> null
}

// [ending]: the pet's line follows it, as on Home (a pet that never dies doesn't "see the light")
fun headsUpNote(kind: HeadsUp, name: String, count: Int, limit: Int, ending: Ending = Ending.DIES): HeadsUpNote = when (kind) {
    HeadsUp.FEW_LEFT -> HeadsUpNote(plural(R.plurals.note_reels_left_today, limit - count), txt(R.string.note_few_left_body, name, Today(count, limit, name, true, ending).status))
    HeadsUp.LAST -> HeadsUpNote(txt(R.string.note_last_reel_title), txt(R.string.note_last_reel_body, name))
}
