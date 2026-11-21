package dev.vishnuv.realitycheck.ui.home

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.overlay.SceneChoice
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.scene.stageFor
import java.time.Duration
import java.time.ZonedDateTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow

// What the home shows for today: the count against the limit, in the pet's voice.
// Raising the limit above the count revives the pet, so nothing here is stored.
// ending: how the scene is at the limit; the baby ends very sick rather than dead (owner's decision 2026-11-05),
// and the scenes from tools/scenes end hurt
// stopped: listed as on in Android's settings but not running (the phone stopped it), so not watching either
data class Today(val count: Int, val limit: Int, val name: String, val watching: Boolean, val ending: Ending = Ending.DIES, val stopped: Boolean = false) {
    val dead: Boolean get() = count >= limit.coerceAtLeast(1)

    // 0..4 while alive (the pet's idle poses), 5 when dead
    val stage: Int get() = stageFor(count, limit, 6)

    val status: String
        get() = when (stage) {
            0 -> str(R.string.widget_preview_line)
            1 -> str(R.string.today_bit_tense)
            2, 3 -> str(R.string.today_this_is_fine)
            // Only a pet that dies sees the light; one that ends hurt or sick feels awful
            4 -> str(if (ending == Ending.DIES) R.string.today_i_can_see_the_light else R.string.today_i_feel_awful)
            else -> when (ending) {
                Ending.DIES -> str(R.string.today_didn_t_make_it, name)
                Ending.VERY_SICK -> str(R.string.today_is_very_sick, name)
                Ending.HURT -> str(R.string.today_isn_t_okay, name)
            }
        }

    val left: Int get() = (limit - count).coerceAtLeast(0)

    val title: String get() = status
}

enum class Ending { DIES, VERY_SICK, HURT }

// The old pets and the car die and user scenes are treated as dying; the baby ends very sick, and every other
// built-in frame scene ends hurt (nothing in them dies)
fun endingOf(ref: SceneRef): Ending {
    val choice = (ref as? SceneRef.BuiltIn)?.let(SceneChoice::from) ?: return Ending.DIES
    return when {
        choice == SceneChoice.BABY -> Ending.VERY_SICK
        choice.frames != null -> Ending.HURT
        else -> Ending.DIES
    }
}

fun millisToMidnight(now: ZonedDateTime): Long {
    val midnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
    return Duration.between(now, midnight).toMillis()
}

// The ISO date now, and again just after each midnight, so a screen left open rolls over to the new day
fun todayKey(clock: () -> ZonedDateTime): Flow<String> = flow {
    while (true) {
        val now = clock()
        emit(now.toLocalDate().toString())
        delay(millisToMidnight(now) + 50)
    }
}

// The date, restarted by every tick. A delay doesn't count time the phone sleeps through, so a night's sleep
// can leave the midnight wait unfinished; the screen ticks on each resume to read the clock again.
// The same date twice (a clock change) is passed on once.
@OptIn(ExperimentalCoroutinesApi::class)
fun dayFlow(ticks: Flow<Int>, clock: () -> ZonedDateTime): Flow<String> =
    ticks.flatMapLatest { todayKey(clock) }.distinctUntilChanged()
