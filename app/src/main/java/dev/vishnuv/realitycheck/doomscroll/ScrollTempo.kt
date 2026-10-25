package dev.vishnuv.realitycheck.doomscroll

import dev.vishnuv.realitycheck.doomscroll.detect.Detection

// What hits the pet for one accepted reel change; faster sustained scrolling brings heavier weapons
enum class Weapon(val damage: Int) {
    BOW(1),
    BLASTER(2),
    MACHINE_GUN(3),
}

// Every scroll-speed knob in one place. These are tuning defaults chosen for feel, not established
// behavioural science. Pace is the mean gap between accepted (deduplicated) reel changes.
object TempoTuning {
    // Entry pace: about 1 reel/s for the blaster, 2 reels/s for the machine gun
    const val BLASTER_ENTER_GAP_MS = 1_000L
    const val MACHINE_GUN_ENTER_GAP_MS = 500L

    // Hysteresis: a tier is kept until the recent pace is clearly slower than its entry pace
    const val BLASTER_EXIT_GAP_MS = 1_400L
    const val MACHINE_GUN_EXIT_GAP_MS = 700L

    // Gaps averaged before escalating, so a single quick swipe (one short gap) can't escalate.
    // The machine gun needs the pace held over five reels in a row.
    const val BLASTER_GAPS = 2
    const val MACHINE_GUN_GAPS = 4

    // A tier holds at least this long before it may drop, so weapons don't flicker
    const val MIN_TIER_MS = 1_500L

    // A pause this long forgets the pace entirely
    const val INACTIVITY_RESET_MS = 3_000L
}

// Estimates scrolling pace from accepted reel changes only (never raw accessibility events, which
// repeat for the same reel). Times are monotonic milliseconds. One instance per service run, so a
// restarted service starts fresh.
class ScrollTempo {

    private val gaps = ArrayDeque<Long>()
    private var lastPackage: String? = null
    private var lastAt: Long? = null
    private var weapon = Weapon.BOW
    private var weaponSince = 0L

    fun onReel(packageName: String, now: Long): Weapon {
        val previous = lastAt
        if (packageName != lastPackage || previous == null || now - previous > TempoTuning.INACTIVITY_RESET_MS) {
            reset()
        } else {
            gaps.addLast(now - previous)
            while (gaps.size > TempoTuning.MACHINE_GUN_GAPS) gaps.removeFirst()
        }
        lastPackage = packageName
        lastAt = now

        val target = target()
        // Escalation is already gated by needing several gaps; dropping waits out the minimum duration
        if (target > weapon || (target < weapon && now - weaponSince >= TempoTuning.MIN_TIER_MS)) {
            weapon = target
            weaponSince = now
        }
        return weapon
    }

    // Leaving the reel app, switching it off or a long pause: no pace carries over
    fun reset() {
        gaps.clear()
        lastPackage = null
        lastAt = null
        weapon = Weapon.BOW
        weaponSince = 0L
    }

    private fun target(): Weapon {
        val recent = meanOfLast(TempoTuning.BLASTER_GAPS)
        val sustained = meanOfLast(TempoTuning.MACHINE_GUN_GAPS)
        return when {
            weapon == Weapon.MACHINE_GUN && recent != null && recent <= TempoTuning.MACHINE_GUN_EXIT_GAP_MS -> Weapon.MACHINE_GUN
            sustained != null && sustained <= TempoTuning.MACHINE_GUN_ENTER_GAP_MS -> Weapon.MACHINE_GUN
            weapon >= Weapon.BLASTER && recent != null && recent <= TempoTuning.BLASTER_EXIT_GAP_MS -> Weapon.BLASTER
            recent != null && recent <= TempoTuning.BLASTER_ENTER_GAP_MS -> Weapon.BLASTER
            else -> Weapon.BOW
        }
    }

    private fun meanOfLast(n: Int): Double? = if (gaps.size < n) null else gaps.takeLast(n).average()
}

// One accepted reel change: one counted reel, whose damage depends on the pace
data class ReelHit(val weapon: Weapon) {
    val damage: Int get() = weapon.damage
}

// Joins deduplication and pace so damage can only follow a newly counted reel, exactly once
class ReelScoring(private val counter: ReelCounter, private val tempo: ScrollTempo) {

    fun onDetection(packageName: String, detection: Detection, dayStart: Long, now: Long): ReelHit? =
        if (counter.onDetection(packageName, detection, dayStart)) ReelHit(tempo.onReel(packageName, now)) else null

    fun resetPace() = tempo.reset()
}
