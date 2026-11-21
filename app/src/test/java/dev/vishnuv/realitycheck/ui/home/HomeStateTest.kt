package dev.vishnuv.realitycheck.ui.home

import dev.vishnuv.realitycheck.ui.theme.DarkRcColors
import dev.vishnuv.realitycheck.ui.theme.LightRcColors
import dev.vishnuv.realitycheck.ui.theme.contrast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeStateTest {
    private val minute = 60_000L
    private val hour = 60 * minute

    @Test fun watchingStatus() =
        assertEquals("Watching your reels", watchingLabel(Today(18, 30, "Cat", true)))

    // The count is real, so the status keeps the pet's voice; the pill carries the warning
    @Test fun notWatchingStatus() {
        val today = Today(18, 30, "Cat", false)
        assertEquals("Not watching. Turn on in Accessibility", watchingLabel(today))
        assertEquals("This is fine.", today.status)
    }

    // Listed as on, but the phone stopped the service: "Watching your reels" would be a lie
    @Test fun stoppedStatus() {
        val today = Today(18, 30, "Cat", watching = false, stopped = true)
        assertEquals("Stopped. Turn it off and on", watchingLabel(today))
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

    // Dead, the sheet never offers a limit that leaves the pet dead
    @Test fun deadFloor() {
        val dead = Today(34, 30, "Cat", true)
        assertEquals(35, limitFloor(dead))
        assertFalse(presetEnabled(dead, 15))
        assertFalse(presetEnabled(dead, 30))
        assertTrue(presetEnabled(dead, 50))
        assertEquals(35, stepLimit(40, -1, limitFloor(dead)))
        assertEquals(35, stepLimit(35, -1, limitFloor(dead)))
        assertEquals(40, limitFloor(Today(35, 30, "Cat", true)))
    }

    @Test fun aliveFloor() {
        val alive = Today(18, 30, "Cat", true)
        assertEquals(1, limitFloor(alive))
        assertTrue(presetEnabled(alive, 15))
    }

    @Test fun stageDescriptions() {
        assertEquals("Cat, 18 of 30 reels", stageDescription(Today(18, 30, "Cat", true)))
        assertEquals("Cat, dead", stageDescription(Today(34, 30, "Cat", true)))
        // Nothing in the baby or the scenes from tools/scenes dies
        assertEquals("Baby, very sick", stageDescription(Today(30, 30, "Baby", true, Ending.VERY_SICK)))
        assertEquals("Fox, not okay", stageDescription(Today(30, 30, "Fox", true, Ending.HURT)))
        // A limit of 1 reads in the singular
        assertEquals("Cat, 0 of 1 reel", stageDescription(Today(0, 1, "Cat", true)))
    }

    @Test fun wellsReadOnTheSheet() {
        assertTrue(contrast(sheetWell(DarkRcColors), DarkRcColors.sheet) >= 1.25)
        assertEquals(LightRcColors.card, sheetWell(LightRcColors))
    }

    // A ~844 dp phone: a full-size pet centred at 42% with the count right under it
    @Test fun roomyScreenKeepsTheMockup() {
        val slot = stageSlot(viewport = 844, top = 158, below = 170, doors = 80, gap = 16, maxPet = 210, minSlot = 120)
        assertEquals(301, slot)
        val spot = petSpot(158f, slot.toFloat(), 844f, 210f)
        assertEquals(210f, spot.size)
        assertEquals(844 * 0.42f, spot.centerY, 1f)
    }

    // 640 dp at font scale 1.3: the pet shrinks to the room left, and stays inside its slot
    @Test fun shortScreenShrinksThePet() {
        val slot = stageSlot(viewport = 640, top = 158, below = 199, doors = 80, gap = 16, maxPet = 210, minSlot = 120)
        assertEquals(187, slot)
        val spot = petSpot(158f, slot.toFloat(), 640f, 210f)
        assertEquals(187f, spot.size)
        assertEquals(158f + 187f / 2, spot.centerY, 0.01f)
    }

    // A pet at its end is lifted a tenth of its size toward the light, but never out of its slot: when it fills the
    // slot (a big font) a full lift put its head over the "Watching your reels" pill
    @Test fun aLiftedPetStaysUnderThePill() {
        val roomy = petSpot(158f, 301f, 844f, 210f)
        assertEquals(21f, deadLift(roomy, slotTop = 158f, share = 0.1f), 0.01f)
        val tight = petSpot(158f, 187f, 640f, 210f)
        assertEquals(0f, deadLift(tight, slotTop = 158f, share = 0.1f), 0.01f)
        // Some room, less than a tenth: it takes what there is
        val some = PetSpot(centerY = 158f + 100f + 8f, size = 200f)
        assertEquals(8f, deadLift(some, slotTop = 158f, share = 0.1f), 0.01f)
    }

    // Landscape can't fit: the slot keeps its minimum and the home scrolls
    @Test fun landscapeKeepsAMinimum() =
        assertEquals(120, stageSlot(viewport = 360, top = 158, below = 170, doors = 80, gap = 16, maxPet = 210, minSlot = 120))
}
