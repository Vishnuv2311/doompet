package dev.vishnuv.realitycheck.doomscroll

import dev.vishnuv.realitycheck.doomscroll.detect.Detection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScrollTempoTest {

    private val yt = "com.google.android.youtube"
    private val ig = "com.instagram.android"

    // Feeds accepted reel changes at the given gaps (ms) and returns the weapon for each one
    private fun ScrollTempo.feed(vararg gaps: Long, start: Long = 10_000L, pkg: String = yt): List<Weapon> {
        var t = start
        return listOf(onReel(pkg, t)) + gaps.map { t += it; onReel(pkg, t) }
    }

    @Test
    fun `slow scrolling stays on the bow`() {
        assertEquals(List(6) { Weapon.BOW }, ScrollTempo().feed(1_500, 2_000, 1_200, 1_800, 2_500))
    }

    @Test
    fun `a single fast swipe does not escalate`() {
        val weapons = ScrollTempo().feed(2_000, 150, 2_000)
        assertEquals(List(4) { Weapon.BOW }, weapons)
    }

    @Test
    fun `two quick swipes in a row never reach the machine gun`() {
        val weapons = ScrollTempo().feed(150, 150)
        assertEquals(Weapon.BLASTER, weapons.last())
    }

    @Test
    fun `about one reel per second for a few reels brings the blaster`() {
        val weapons = ScrollTempo().feed(900, 900, 900)
        assertEquals(listOf(Weapon.BOW, Weapon.BOW, Weapon.BLASTER, Weapon.BLASTER), weapons)
    }

    @Test
    fun `sustained two reels per second escalates step by step to the machine gun`() {
        val weapons = ScrollTempo().feed(450, 450, 450, 450, 450)
        assertEquals(
            listOf(Weapon.BOW, Weapon.BOW, Weapon.BLASTER, Weapon.BLASTER, Weapon.MACHINE_GUN, Weapon.MACHINE_GUN),
            weapons,
        )
    }

    @Test
    fun `hysteresis keeps the machine gun through a slightly slower reel`() {
        val tempo = ScrollTempo()
        tempo.feed(450, 450, 450, 450, 450)
        // 600 ms is slower than the 500 ms entry pace but inside the 700 ms exit pace
        assertEquals(Weapon.MACHINE_GUN, tempo.onReel(yt, 10_000L + 5 * 450 + 600))
    }

    @Test
    fun `a tier holds for a minimum time before dropping`() {
        val tempo = ScrollTempo()
        val start = 10_000L
        // Machine gun entered at start + 1800
        tempo.feed(450, 450, 450, 450, start = start)
        val enteredAt = start + 4 * 450
        // Clearly slower right away, but within MIN_TIER_MS of entering: no flicker down
        assertEquals(Weapon.MACHINE_GUN, tempo.onReel(yt, enteredAt + 1_200))
        // Still slow once the minimum has passed: drops
        assertEquals(Weapon.BLASTER, tempo.onReel(yt, enteredAt + 1_200 + 1_200))
    }

    @Test
    fun `slowing down steps intensity back to the bow`() {
        val tempo = ScrollTempo()
        var t = 10_000L
        tempo.onReel(yt, t)
        repeat(6) { t += 450; tempo.onReel(yt, t) }
        val after = (1..4).map { t += 2_000; tempo.onReel(yt, t) }
        assertEquals(Weapon.BOW, after.last())
    }

    @Test
    fun `a pause forgets the pace`() {
        val tempo = ScrollTempo()
        tempo.feed(450, 450, 450, 450, 450)
        val last = 10_000L + 5 * 450
        assertEquals(Weapon.BOW, tempo.onReel(yt, last + TempoTuning.INACTIVITY_RESET_MS + 1))
        // and needs several reels again before escalating
        assertEquals(Weapon.BOW, tempo.onReel(yt, last + TempoTuning.INACTIVITY_RESET_MS + 400))
    }

    @Test
    fun `switching apps starts the pace over`() {
        val tempo = ScrollTempo()
        tempo.feed(450, 450, 450, 450, 450)
        val last = 10_000L + 5 * 450
        assertEquals(Weapon.BOW, tempo.onReel(ig, last + 450))
        assertEquals(Weapon.BOW, tempo.onReel(ig, last + 900))
    }

    @Test
    fun `reset clears the pace`() {
        val tempo = ScrollTempo()
        tempo.feed(450, 450, 450, 450, 450)
        tempo.reset()
        assertEquals(Weapon.BOW, tempo.onReel(yt, 10_000L + 6 * 450))
    }

    @Test
    fun `a restarted service starts with a fresh pace`() {
        ScrollTempo().feed(450, 450, 450, 450, 450)
        // The service creates a new ScrollTempo when it reconnects
        assertEquals(Weapon.BOW, ScrollTempo().onReel(yt, 10_000L + 6 * 450))
    }

    @Test
    fun `damage multipliers are 1, 2 and 3`() {
        assertEquals(listOf(1, 2, 3), Weapon.entries.map { it.damage })
    }

    @Test
    fun `repeated detections of one reel are scored once`() {
        val scoring = ReelScoring(ReelCounter(), ScrollTempo())
        val day = 1_000_000L
        val reel = Detection.Reel("a")
        val hits = (0 until 20).mapNotNull { scoring.onDetection(yt, reel, day, now = 10_000L + it * 50L) }
        assertEquals(listOf(ReelHit(Weapon.BOW)), hits)
    }

    @Test
    fun `duplicate events do not speed up the pace`() {
        val scoring = ReelScoring(ReelCounter(), ScrollTempo())
        val day = 1_000_000L
        var t = 10_000L
        val weapons = mutableListOf<Weapon>()
        // Five reels a slow 1.5 s apart, each reported by many accessibility events 50 ms apart
        repeat(5) { i ->
            repeat(10) { scoring.onDetection(yt, Detection.Reel("r$i"), day, t)?.let { weapons += it.weapon }; t += 50 }
            t += 1_000
        }
        assertEquals(List(5) { Weapon.BOW }, weapons)
    }

    @Test
    fun `non reel screens are never scored`() {
        val scoring = ReelScoring(ReelCounter(), ScrollTempo())
        assertNull(scoring.onDetection(yt, Detection.ReelScreenUnknown, 1_000_000L, 10_000L))
        assertNull(scoring.onDetection(yt, Detection.NotReelScreen, 1_000_000L, 10_000L))
    }
}
