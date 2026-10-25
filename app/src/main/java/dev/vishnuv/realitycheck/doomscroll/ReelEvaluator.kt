package dev.vishnuv.realitycheck.doomscroll

import dev.vishnuv.realitycheck.doomscroll.data.DayTotals
import dev.vishnuv.realitycheck.doomscroll.data.DoomScrollSettings
import dev.vishnuv.realitycheck.doomscroll.detect.Detection
import dev.vishnuv.realitycheck.doomscroll.service.OverlayCommand

// Where the evaluator keeps a day's totals and records death
interface ReelStore {
    suspend fun totals(day: Long): DayTotals
    suspend fun increment(day: Long, packageName: String, damage: Int): DayTotals
    suspend fun recordDeath(day: Long)
}

// What the accessibility service does with one detection, free of Android so it can be tested.
// One accepted reel adds exactly one to the count and its weapon's damage, in one store write.
class ReelEvaluator(private val scoring: ReelScoring, private val store: ReelStore) {

    private var totalsDay: Long? = null
    private var totals = DayTotals(0, 0)
    // Set as soon as death is recorded, before the DataStore write comes back through settings
    private var diedOnDay: Long? = null

    // Not tracking this app right now (another app, Doom Scroll or the app switched off, or blocked)
    fun offTracking(): List<OverlayCommand> {
        scoring.resetPace()
        return listOf(OverlayCommand.Hide)
    }

    suspend fun evaluate(
        packageName: String,
        detection: Detection,
        settings: DoomScrollSettings,
        today: Long,
        now: Long,
    ): List<OverlayCommand> {
        if (detection !is Detection.Reel) return listOf(OverlayCommand.Hide)

        if (totalsDay != today) {
            totalsDay = today
            totals = store.totals(today)
        }
        val hit = scoring.onDetection(packageName, detection, today, now)
        if (hit != null) totals = store.increment(today, packageName, hit.damage)

        // The local copy only bridges the DataStore write; once settings carry it, settings decide,
        // so raising the limit (which clears it) revives the pet. No death in settings and a limit above
        // today's damage means that revive already happened, even if no evaluation saw settings carry it
        val revived = settings.diedOnDay == null && settings.dailyLimit > totals.damage
        if (diedOnDay != null && (settings.diedOnDay == diedOnDay || revived)) diedOnDay = null
        // A stale value from yesterday must not hide today's death
        val died = listOfNotNull(settings.diedOnDay, diedOnDay).maxOrNull()
        val justDied = AnimalHealth.shouldRecordDeath(totals.damage, settings.dailyLimit, died, today)
        if (justDied) {
            diedOnDay = today
            store.recordDeath(today)
        }
        val state = AnimalHealth.state(totals.damage, settings.dailyLimit, if (justDied) today else died, today)

        // While death is about to play, keep showing the living animal until the hit lands
        val show = OverlayCommand.Show(settings.animal, if (justDied) state.copy(dead = false) else state, totals.count)
        if (hit == null && !justDied) return listOf(show)
        return listOf(show, OverlayCommand.Hit(state, justDied, hit?.weapon ?: Weapon.BOW))
    }
}
