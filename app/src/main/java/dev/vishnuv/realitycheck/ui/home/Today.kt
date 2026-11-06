package dev.vishnuv.realitycheck.ui.home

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
// survives: a scene that ends very sick rather than dead (the baby, owner's decision 2026-11-05)
data class Today(val count: Int, val limit: Int, val name: String, val watching: Boolean, val survives: Boolean = false) {
    val dead: Boolean get() = count >= limit.coerceAtLeast(1)

    // 0..4 while alive (the pet's idle poses), 5 when dead
    val stage: Int get() = stageFor(count, limit, 6)

    val status: String
        get() = when (stage) {
            0 -> "All good."
            1 -> "Bit tense."
            2, 3 -> "This is fine."
            4 -> "I can see the light."
            else -> if (survives) "$name is very sick." else "$name didn't make it."
        }

    val left: Int get() = (limit - count).coerceAtLeast(0)

    val title: String get() = status
}

// The scenes whose last stage is very sick, not dead: only the baby
fun survivesLimit(ref: SceneRef): Boolean = ref is SceneRef.BuiltIn && SceneChoice.from(ref) == SceneChoice.BABY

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
