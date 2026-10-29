package dev.vishnuv.realitycheck.scene.living

// Sleep and wake. A hit always changes what the victim was doing: a sleeping one jolts awake, and while it
// is not hurt yet it dozes off again a while after the hit; from hurt.from on it is too sore to sleep.
// Only an awake victim sees a throw coming. Ported from the lab's canDoze, sleepsNow, addHit and stepNew.

const val DOZE_AFTER_MS = 1800L
const val DOZE_MS = 2600L
const val ZZZ_EVERY_MS = 1100L

class Wake(private val sleep: SleepSpec, private val hurtFrom: Float) {
    // 0 asleep .. 1 awake
    var level = 1f
        private set
    var wokeAt = Long.MIN_VALUE / 2
        private set
    var hitAt = Long.MIN_VALUE / 2
        private set

    private val sleeper get() = sleep.start == Start.ASLEEP

    fun canDoze(count: Int, limit: Int): Boolean = sleeper && sleep.dozesOff && damageFraction(count, limit) < hurtFrom

    // Today's state when the scene appears: asleep before the first hit, or again if it could have dozed off
    fun start(count: Int, limit: Int) {
        level = if (sleeper && (count == 0 || canDoze(count, limit))) 0f else 1f
    }

    // True when this hit woke it up (the view shows a startle and clears the Zzz)
    fun onHit(now: Long): Boolean {
        hitAt = now
        val woke = sleeper && level < 0.5f
        if (woke) wokeAt = now
        level = 1f
        return woke
    }

    fun step(now: Long, dtMs: Long, count: Int, limit: Int, final: Boolean) {
        if (final || level <= 0f || !canDoze(count, limit)) return
        if (now - hitAt > DOZE_AFTER_MS) level = (level - dtMs.toFloat() / DOZE_MS).coerceAtLeast(0f)
    }

    fun braces(flying: Boolean, afraid: Boolean): Boolean = flying && afraid && level > 0.5f

    fun showsZzz(): Boolean = sleeper && level < 0.3f
}
