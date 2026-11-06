package dev.vishnuv.realitycheck.notes

import dev.vishnuv.realitycheck.ui.home.Today
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime

// What the pet's notes say and when, in its deadpan voice. Pure, so it's JVM-tested.

data class MorningNote(val title: String, val body: String, val survived: Boolean)

// Yesterday, judged by yesterday's own limit. Only sent for a day the service was watching.
fun morningNote(name: String, count: Int, limit: Int): MorningNote =
    if (count < limit) {
        MorningNote("$name made it through yesterday.", "$count of $limit reels. Today starts fresh.", survived = true)
    } else {
        MorningNote("$name had a rough day yesterday.", "$count reels, limit $limit. Back to full health today.", survived = false)
    }

const val MORNING_HOUR = 9

// How long until the next 9:00 local time (tomorrow's when it's 9:00 or later), DST included
fun untilNextMorning(now: ZonedDateTime, hour: Int = MORNING_HOUR): Duration {
    var next = now.with(LocalTime.of(hour, 0))
    if (!next.isAfter(now)) next = now.toLocalDate().plusDays(1).atTime(hour, 0).atZone(now.zone)
    return Duration.between(now, next)
}

enum class HeadsUp { FEW_LEFT, LAST }

data class HeadsUpNote(val title: String, val body: String)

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

fun headsUpNote(kind: HeadsUp, name: String, count: Int, limit: Int): HeadsUpNote = when (kind) {
    HeadsUp.FEW_LEFT -> HeadsUpNote("${limit - count} reels left today.", "$name: “${Today(count, limit, name, true).status}”")
    HeadsUp.LAST -> HeadsUpNote("Last reel.", "One more and $name takes the last hit.")
}
