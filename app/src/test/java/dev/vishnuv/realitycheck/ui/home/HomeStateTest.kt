package dev.vishnuv.realitycheck.ui.home

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeStateTest {
    private val minute = 60_000L
    private val hour = 60 * minute

    @Test fun watchingStatus() =
        assertEquals("Watching Instagram and YouTube", watchingLabel(Today(18, 30, "Cat", true)))

    // The count is real, so the status keeps the pet's voice; the pill carries the warning
    @Test fun notWatchingStatus() {
        val today = Today(18, 30, "Cat", false)
        assertEquals("Not watching. Turn on in Accessibility", watchingLabel(today))
        assertEquals("This is fine.", today.status)
    }

    @Test fun hoursAndMinutes() {
        assertEquals("5h 14m", durationText(5 * hour + 14 * minute))
        assertEquals("Back at midnight, in 5h 14m", backAtMidnight(5 * hour + 14 * minute))
    }

    @Test fun minutesOnly() = assertEquals("9m", durationText(9 * minute))

    // Part of a minute counts as a minute, so it never says 0m before midnight
    @Test fun partMinuteRoundsUp() {
        assertEquals("1m", durationText(20_000))
        assertEquals("1h 0m", durationText(59 * minute + 1))
    }

    @Test fun health() {
        assertEquals("Health 12 of 30", healthLabel(Today(18, 30, "Cat", true)))
        assertEquals("Health 0 of 30", healthLabel(Today(34, 30, "Cat", true)))
    }

    @Test fun stepperClamps() {
        assertEquals(35, stepLimit(30, +1))
        assertEquals(25, stepLimit(30, -1))
        assertEquals(1, stepLimit(3, -1))
        assertEquals(500, stepLimit(498, +1))
        assertEquals(6, stepLimit(1, +1))
    }

    // Opened alive, the sheet shows the limit; opened dead, a limit past today's count, so saving revives
    @Test fun sheetStart() {
        assertEquals(30, limitSheetStart(Today(18, 30, "Cat", true)))
        assertEquals(45, limitSheetStart(Today(34, 30, "Cat", true)))
        assertEquals(40, limitSheetStart(Today(30, 30, "Cat", true)))
        assertEquals(500, limitSheetStart(Today(499, 400, "Cat", true)))
    }
}
