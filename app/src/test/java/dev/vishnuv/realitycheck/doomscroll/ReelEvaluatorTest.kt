package dev.vishnuv.realitycheck.doomscroll

import dev.vishnuv.realitycheck.doomscroll.data.DayTotals
import dev.vishnuv.realitycheck.doomscroll.data.DoomScrollSettings
import dev.vishnuv.realitycheck.doomscroll.detect.Detection
import dev.vishnuv.realitycheck.doomscroll.service.OverlayCommand
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReelEvaluatorTest {

    private val yt = "com.google.android.youtube"
    private val day1 = 1_000_000L
    private val day2 = day1 + 86_400_000L

    private class FakeStore : ReelStore {
        val rows = HashMap<Pair<Long, String>, DayTotals>()
        var increments = 0
        val deaths = mutableListOf<Long>()

        override suspend fun totals(day: Long) = rows.filterKeys { it.first == day }.values
            .fold(DayTotals(0, 0)) { a, b -> DayTotals(a.count + b.count, a.damage + b.damage) }

        override suspend fun increment(day: Long, packageName: String, damage: Int): DayTotals {
            increments++
            val row = rows[day to packageName] ?: DayTotals(0, 0)
            rows[day to packageName] = DayTotals(row.count + 1, row.damage + damage)
            return totals(day)
        }

        override suspend fun recordDeath(day: Long) {
            deaths += day
        }
    }

    private val store = FakeStore()
    private fun evaluator() = ReelEvaluator(ReelScoring(ReelCounter(), ScrollTempo()), store)
    private fun settings(limit: Int = 30, diedOnDay: Long? = null) = DoomScrollSettings(dailyLimit = limit, diedOnDay = diedOnDay)

    // Shows `reels` distinct reels `gapMs` apart, each reported by `eventsPerReel` evaluations
    private suspend fun ReelEvaluator.scroll(
        reels: Int, gapMs: Long, eventsPerReel: Int = 1, day: Long = day1, settings: DoomScrollSettings = settings(),
        startAt: Long = 10_000L, tag: String = "r",
    ): List<OverlayCommand> {
        val out = mutableListOf<OverlayCommand>()
        var t = startAt
        repeat(reels) { i ->
            repeat(eventsPerReel) { out += evaluate(yt, Detection.Reel("$tag$i"), settings, day, t) }
            t += gapMs
        }
        return out
    }

    private fun List<OverlayCommand>.hits() = filterIsInstance<OverlayCommand.Hit>()

    @Test
    fun `slow reels count one and damage one each`() = runTest {
        evaluator().scroll(reels = 5, gapMs = 2_000)
        assertEquals(DayTotals(5, 5), store.totals(day1))
    }

    @Test
    fun `many evaluations of one reel apply damage exactly once`() = runTest {
        val commands = evaluator().scroll(reels = 1, gapMs = 0, eventsPerReel = 25)
        assertEquals(1, store.increments)
        assertEquals(1, commands.hits().size)
        assertEquals(DayTotals(1, 1), store.totals(day1))
    }

    @Test
    fun `fast scrolling keeps the raw count but weighs damage`() = runTest {
        val commands = evaluator().scroll(reels = 8, gapMs = 400, eventsPerReel = 3)
        val totals = store.totals(day1)
        assertEquals(8, totals.count)
        // bow, bow, blaster, blaster, then machine gun for the rest: 1+1+2+2+3+3+3+3
        assertEquals(18, totals.damage)
        assertEquals(listOf(1, 1, 2, 2, 3, 3, 3, 3), commands.hits().map { it.weapon.damage })
        // The overlay's count bubble shows reels, not damage
        assertEquals(8, commands.filterIsInstance<OverlayCommand.Show>().last().todayCount)
    }

    @Test
    fun `weighted damage kills before the raw count reaches the limit`() = runTest {
        val commands = evaluator().scroll(reels = 8, gapMs = 400, settings = settings(limit = 15))
        val deathHit = commands.hits().single { it.justDied }
        assertTrue(deathHit.state.dead)
        assertTrue(store.totals(day1).count < 15)
        assertEquals(listOf(day1), store.deaths)
    }

    @Test
    fun `death is recorded once and the living pose shows until the death hit lands`() = runTest {
        val commands = evaluator().scroll(reels = 6, gapMs = 2_000, settings = settings(limit = 5))
        assertEquals(listOf(day1), store.deaths)
        val deathIndex = commands.indexOfFirst { it is OverlayCommand.Hit && it.justDied }
        assertFalse((commands[deathIndex - 1] as OverlayCommand.Show).state.dead)
        // The reel after death only shows the dead pet
        assertTrue((commands.last() as OverlayCommand.Hit).state.dead)
        assertFalse((commands.last() as OverlayCommand.Hit).justDied)
    }

    @Test
    fun `persisted death holds even with no damage reloaded`() = runTest {
        val commands = evaluator().scroll(reels = 1, gapMs = 0, settings = settings(diedOnDay = day1))
        assertTrue(commands.hits().single().state.dead)
        assertTrue(store.deaths.isEmpty())
    }

    @Test
    fun `a new day starts with full health and a live pet`() = runTest {
        val evaluator = evaluator()
        evaluator.scroll(reels = 6, gapMs = 2_000, settings = settings(limit = 5))
        val next = evaluator.scroll(reels = 1, gapMs = 0, day = day2, settings = settings(limit = 30, diedOnDay = day1), startAt = 900_000L, tag = "n")
        val hit = next.hits().single()
        assertFalse(hit.state.dead)
        assertEquals(0, hit.state.stage)
        assertEquals(DayTotals(1, 1), store.totals(day2))
    }

    @Test
    fun `existing damage is reloaded rather than reset`() = runTest {
        store.rows[day1 to yt] = DayTotals(10, 24)
        val commands = evaluator().scroll(reels = 1, gapMs = 0, settings = settings(limit = 30))
        assertEquals(DayTotals(11, 25), store.totals(day1))
        assertEquals(4, commands.hits().single().state.stage)
    }

    @Test
    fun `a stale death from yesterday does not hide today's death`() = runTest {
        val evaluator = evaluator()
        evaluator.scroll(reels = 5, gapMs = 2_000, day = day2, settings = settings(limit = 5, diedOnDay = day1))
        // DataStore hasn't caught up yet, so settings still say yesterday: still dead, no second record
        val more = evaluator.scroll(reels = 1, gapMs = 0, day = day2, settings = settings(limit = 50, diedOnDay = day1), startAt = 100_000L, tag = "x")
        assertTrue(more.hits().single().state.dead)
        assertEquals(listOf(day2), store.deaths)
    }

    @Test
    fun `raising the limit above today's damage revives the pet, and it can die again`() = runTest {
        val evaluator = evaluator()
        evaluator.scroll(reels = 6, gapMs = 2_000, settings = settings(limit = 5))
        // DataStore catches up with the recorded death
        evaluator.scroll(reels = 1, gapMs = 0, settings = settings(limit = 5, diedOnDay = day1), startAt = 100_000L, tag = "a")
        // The new limit cleared diedOnDay: 8 damage so far, 10 allowed
        val revived = evaluator.scroll(reels = 1, gapMs = 0, settings = settings(limit = 10), startAt = 200_000L, tag = "b")
        assertFalse(revived.hits().single().state.dead)
        val again = evaluator.scroll(reels = 2, gapMs = 2_000, settings = settings(limit = 10), startAt = 300_000L, tag = "c")
        assertTrue(again.hits().last().justDied)
        assertEquals(listOf(day1, day1), store.deaths)
    }

    @Test
    fun `a revive before settings echo the death still revives the pet`() = runTest {
        val evaluator = evaluator()
        evaluator.scroll(reels = 6, gapMs = 2_000, settings = settings(limit = 5))
        // The user left the reel app right after death and raised the limit before any evaluation
        // saw diedOnDay in settings: 6 damage so far, 10 allowed
        val revived = evaluator.scroll(reels = 1, gapMs = 0, settings = settings(limit = 10), startAt = 200_000L, tag = "b")
        assertFalse((revived.first() as OverlayCommand.Show).state.dead)
        assertFalse(revived.hits().single().state.dead)
    }

    @Test
    fun `leaving the tracked app resets the pace`() = runTest {
        val evaluator = evaluator()
        evaluator.scroll(reels = 6, gapMs = 400)
        assertEquals(listOf(OverlayCommand.Hide), evaluator.offTracking())
        val after = evaluator.scroll(reels = 1, gapMs = 0, startAt = 10_000L + 6 * 400, tag = "y")
        assertEquals(Weapon.BOW, after.hits().single().weapon)
    }

    @Test
    fun `non reel screens hide the pet without counting`() = runTest {
        val evaluator = evaluator()
        assertEquals(listOf(OverlayCommand.Hide), evaluator.evaluate(yt, Detection.NotReelScreen, settings(), day1, 1L))
        assertEquals(listOf(OverlayCommand.Hide), evaluator.evaluate(yt, Detection.ReelScreenUnknown, settings(), day1, 2L))
        assertEquals(0, store.increments)
    }
}
