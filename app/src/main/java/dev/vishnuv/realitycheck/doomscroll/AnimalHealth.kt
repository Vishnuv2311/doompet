package dev.vishnuv.realitycheck.doomscroll

data class AnimalState(val stage: Int, val dead: Boolean)

// The daily limit is the pet's health budget, spent by pace-weighted damage (see Weapon), not by
// the raw reel count: one reel costs 1 at a normal pace and up to 3 when scrolling very fast.
object AnimalHealth {

    const val DEFAULT_LIMIT = 30
    val LIMIT_RANGE = 5..500
    const val ALIVE_STAGES = 5

    // Death sticks for the day once recorded, even after a hit-free reload; only a new day or raising
    // the limit above today's damage (which clears diedOnDay) revives the animal
    fun state(damage: Int, limit: Int, diedOnDay: Long?, today: Long): AnimalState {
        val dead = diedOnDay == today || damage >= limit
        val stage = if (dead) ALIVE_STAGES - 1 else minOf(ALIVE_STAGES - 1, damage * ALIVE_STAGES / limit)
        return AnimalState(stage, dead)
    }

    fun shouldRecordDeath(damage: Int, limit: Int, diedOnDay: Long?, today: Long): Boolean =
        diedOnDay != today && damage >= limit

    fun healthLeft(damage: Int, limit: Int): Int = (limit - damage).coerceAtLeast(0)
}
