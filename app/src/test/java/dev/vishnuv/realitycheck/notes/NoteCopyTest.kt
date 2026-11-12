package dev.vishnuv.realitycheck.notes

import dev.vishnuv.realitycheck.ui.home.Ending
import dev.vishnuv.realitycheck.util.english
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteCopyTest {
    @Test fun `the morning note says how yesterday went`() {
        val ok = morningNote("Baby", 31, 50)
        assertTrue(ok.survived)
        assertEquals("Baby made it through yesterday.", english(ok.title))
        assertEquals("31 of 50 reels. Today starts fresh.", english(ok.body))
        val bad = morningNote("Cat", 62, 50)
        assertFalse(bad.survived)
        assertEquals("62 reels, limit 50. Back to full health today.", english(bad.body))
        // Reaching the limit is the end of the day, as on Home
        assertFalse(morningNote("Cat", 50, 50).survived)
        // A limit of 1 reads in the singular
        assertEquals("0 of 1 reel. Today starts fresh.", english(morningNote("Cat", 0, 1).body))
        assertEquals("1 reel, limit 1. Back to full health today.", english(morningNote("Cat", 1, 1).body))
    }

    @Test fun `the next morning is today's 9 until 9, then tomorrow's`() {
        val zone = ZoneId.of("Asia/Kolkata")
        assertEquals(Duration.ofHours(2), untilNextMorning(ZonedDateTime.of(2026, 11, 5, 7, 0, 0, 0, zone)))
        assertEquals(Duration.ofHours(24), untilNextMorning(ZonedDateTime.of(2026, 11, 5, 9, 0, 0, 0, zone)))
        assertEquals(Duration.ofHours(10), untilNextMorning(ZonedDateTime.of(2026, 11, 5, 23, 0, 0, 0, zone)))
    }

    @Test fun `a night with a clock change is still 9 local`() {
        val ny = ZoneId.of("America/New_York")
        // 1 Nov 2026: clocks go back an hour at 2:00, so 23:00 to 9:00 is 11 hours
        assertEquals(Duration.ofHours(11), untilNextMorning(ZonedDateTime.of(2026, 10, 31, 23, 0, 0, 0, ny)))
    }

    @Test fun `heads-ups fire on one count each`() {
        assertEquals(HeadsUp.FEW_LEFT, headsUpFor(40, 50))
        assertEquals(HeadsUp.LAST, headsUpFor(49, 50))
        assertNull(headsUpFor(41, 50))
        assertNull(headsUpFor(50, 50))
        // A small limit warns later
        assertEquals(HeadsUp.FEW_LEFT, headsUpFor(15, 20))
        assertNull(headsUpFor(10, 20))
        // A tiny one only at the last reel
        assertEquals(HeadsUp.LAST, headsUpFor(4, 5))
        assertNull(headsUpFor(0, 1))
    }

    @Test fun `heads-up copy`() {
        val few = headsUpNote(HeadsUp.FEW_LEFT, "Cat", 40, 50)
        assertEquals("10 reels left today.", english(few.title))
        assertEquals("Cat: “I can see the light.”", english(few.body))
        // A pet that never dies doesn't see the light
        assertEquals("Baby: “I feel awful.”", english(headsUpNote(HeadsUp.FEW_LEFT, "Baby", 40, 50, Ending.VERY_SICK).body))
        assertEquals("1 reel left today.", english(headsUpNote(HeadsUp.FEW_LEFT, "Baby", 49, 50).title))
        val last = headsUpNote(HeadsUp.LAST, "Cat", 49, 50)
        assertEquals("Last reel.", english(last.title))
        assertEquals("One more and Cat takes the last hit.", english(last.body))
    }
}
