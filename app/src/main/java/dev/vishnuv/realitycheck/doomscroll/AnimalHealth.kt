package dev.vishnuv.realitycheck.doomscroll

data class AnimalState(val stage: Int, val dead: Boolean)

object AnimalHealth {

    const val DEFAULT_LIMIT = 30
    val LIMIT_RANGE = 5..500
    const val ALIVE_STAGES = 5

    // Death sticks for the whole day once recorded, so raising the limit can't revive the animal
    fun state(count: Int, limit: Int, diedOnDay: Long?, today: Long): AnimalState {
        val dead = diedOnDay == today || count >= limit
        val stage = if (dead) ALIVE_STAGES - 1 else minOf(ALIVE_STAGES - 1, count * ALIVE_STAGES / limit)
        return AnimalState(stage, dead)
    }

    fun shouldRecordDeath(count: Int, limit: Int, diedOnDay: Long?, today: Long): Boolean =
        diedOnDay != today && count >= limit
}
