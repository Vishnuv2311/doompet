package dev.vishnuv.realitycheck.ui.home

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.plural
import dev.vishnuv.realitycheck.util.str
import androidx.compose.ui.graphics.Color
import dev.vishnuv.realitycheck.data.SettingsRepository
import dev.vishnuv.realitycheck.ui.theme.RcColors
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// The home's words and numbers, kept out of the composables so they can be tested on the JVM

// The pill under the status: the count can be real while nothing is being watched, so the warning goes here
fun watchingLabel(today: Today): String = when {
    today.watching -> str(R.string.home_state_watching_reel_apps)
    today.stopped -> str(R.string.home_state_stopped)
    else -> str(R.string.home_state_not_watching_turn_on_in)
}

// "5h 14m", or "9m" under an hour. Part of a minute counts as one, so it never reads 0m before midnight.
fun durationText(millis: Long): String {
    val minutes = (millis.coerceAtLeast(0) + MINUTE_MS - 1) / MINUTE_MS
    val h = minutes / 60
    val m = minutes % 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}

fun backAtMidnight(untilMidnight: Long): String = str(R.string.home_state_back_at_midnight_in, durationText(untilMidnight))

fun healthLabel(today: Today): String = str(R.string.home_state_health_of, today.left, today.limit)

// What the stage says to TalkBack; the status line above it is read on its own
fun stageDescription(today: Today): String = when {
    !today.dead -> str(plural(R.plurals.scene_detail_of_reels, today.limit, today.count, today.name))
    today.ending == Ending.DIES -> str(R.string.scene_detail_dead, today.name)
    today.ending == Ending.VERY_SICK -> str(R.string.scene_detail_very_sick, today.name)
    else -> str(R.string.scene_detail_not_okay, today.name)
}

// One press of the limit sheet's − or +, within what the settings store and never below floor
fun stepLimit(value: Int, direction: Int, floor: Int = SettingsRepository.MIN_LIMIT): Int =
    (value + direction * LIMIT_STEP).coerceIn(max(floor, SettingsRepository.MIN_LIMIT), SettingsRepository.MAX_LIMIT)

// The lowest limit the sheet offers: dead, the next multiple of 5 above today's count, so saving always
// brings the pet back
fun limitFloor(today: Today): Int =
    if (today.dead) min((today.count / LIMIT_STEP + 1) * LIMIT_STEP, SettingsRepository.MAX_LIMIT) else SettingsRepository.MIN_LIMIT

// Dead, a preset at or under today's count would leave the pet dead
fun presetEnabled(today: Today, preset: Int): Boolean = !today.dead || preset > today.count

// The stepper's and presets' fill on the sheet. Dark cardRaised on the dark sheet is about 1.07:1, so dark
// uses the switch's off track (#3A3A3D, about 1.3:1); light keeps the grey card on the white sheet.
fun sheetWell(c: RcColors): Color = if (c.isDark) c.switchTrackOff else c.card

// Alive, the sheet opens on today's limit. Dead, it opens past today's count, so saving brings the pet back.
fun limitSheetStart(today: Today): Int {
    if (!today.dead) return today.limit
    val past = (today.count + 10 + LIMIT_STEP - 1) / LIMIT_STEP * LIMIT_STEP
    return past.coerceIn(SettingsRepository.MIN_LIMIT, SettingsRepository.MAX_LIMIT)
}

val LIMIT_PRESETS = listOf(15, 30, 50, 100)

// Home layout. The stage slot sits between the top block (wordmark, title, pill) and the count or
// obituary; the doors are on the floor. Where there's room the pet is PET_MAX_DP and centred at PET_Y of
// the screen, with the count right under it; on short screens and big fonts it shrinks to fit, and below
// minSlot the home scrolls instead. All sizes in px.
fun stageSlot(viewport: Int, top: Int, below: Int, doors: Int, gap: Int, maxPet: Int, minSlot: Int): Int {
    val ideal = (viewport * PET_Y + maxPet / 2f).roundToInt() - top
    val free = viewport - top - below - doors - gap
    return min(max(ideal, maxPet), free).coerceAtLeast(minSlot)
}

data class PetSpot(val centerY: Float, val size: Float)

fun petSpot(slotTop: Float, slotHeight: Float, viewport: Float, maxPet: Float): PetSpot {
    val size = min(maxPet, slotHeight)
    return PetSpot((viewport * PET_Y).coerceIn(slotTop + size / 2, slotTop + slotHeight - size / 2), size)
}

// How far a dead pet is lifted toward the light: a share of its size, but never past the top of its slot, where the
// pill is. With a big font or a short screen the pet fills the slot, and a full lift put it over the pill.
fun deadLift(spot: PetSpot, slotTop: Float, share: Float): Float =
    min(spot.size * share, spot.centerY - spot.size / 2 - slotTop).coerceAtLeast(0f)

// The widget draws its art with room around it, so the home's pet is larger than the overlay's to read as
// large as the mockup's
const val PET_MAX_DP = 260
const val PET_MIN_SLOT_DP = 120
private const val PET_Y = 0.42f

private const val LIMIT_STEP = 5
private const val MINUTE_MS = 60_000L
