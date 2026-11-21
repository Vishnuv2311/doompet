package dev.vishnuv.realitycheck.ui.onboarding.guide

import dev.vishnuv.realitycheck.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuideStepsTest {

    @Test
    fun `brandOf maps manufacturers`() {
        assertEquals(Brand.SAMSUNG, brandOf("samsung"))
        assertEquals(Brand.XIAOMI, brandOf("Xiaomi"))
        assertEquals(Brand.XIAOMI, brandOf("POCO"))
        assertEquals(Brand.XIAOMI, brandOf("Redmi"))
        assertEquals(Brand.GENERIC, brandOf("Google"))
        assertEquals(Brand.GENERIC, brandOf(""))
    }

    @Test
    fun `every kind and brand has steps`() =
        GuideKind.entries.forEach { k -> Brand.entries.forEach { b -> assertTrue("$k/$b", guideSteps(k, b).isNotEmpty()) } }

    @Test
    fun `xiaomi accessibility includes countdown step`() =
        assertEquals(R.string.guide_xiaomi_accessibility_4, guideSteps(GuideKind.ACCESSIBILITY, Brand.XIAOMI).last().text)

    // The animation must show the switch being flipped in every guide, since that's the step people miss
    @Test
    fun `every guide flips a switch`() = GuideKind.entries.forEach { k ->
        Brand.entries.forEach { b -> assertTrue("$k/$b", guideSteps(k, b).any { it.action == StepAction.TOGGLE }) }
    }

    @Test
    fun `usage starts at our row and ends on the switch`() = listOf(GuideKind.USAGE).forEach { k ->
        Brand.entries.forEach { b ->
            val steps = guideSteps(k, b)
            assertEquals("$k/$b", GuideStep(R.string.guide_find_app, StepAction.TAP_ROW), steps.first())
            assertEquals("$k/$b", StepAction.TOGGLE, steps.last().action)
        }
    }

    @Test
    fun `accessibility confirms with the dialog's own button`() {
        assertEquals(GuideStep(R.string.guide_generic_accessibility_3, StepAction.CONFIRM, R.string.guide_button_allow), guideSteps(GuideKind.ACCESSIBILITY, Brand.GENERIC).last())
        assertEquals(GuideStep(R.string.guide_xiaomi_accessibility_4, StepAction.CONFIRM, R.string.guide_button_ok), guideSteps(GuideKind.ACCESSIBILITY, Brand.XIAOMI).last())
    }

    // A row that isn't our app (Installed apps, Downloaded apps) must not show our icon and name
    @Test
    fun `category rows carry their own label`() {
        assertEquals(R.string.guide_row_installed_apps, guideSteps(GuideKind.ACCESSIBILITY, Brand.SAMSUNG).first().label)
        assertEquals(R.string.guide_row_downloaded_apps, guideSteps(GuideKind.ACCESSIBILITY, Brand.XIAOMI).first().label)
        assertEquals(null, guideSteps(GuideKind.ACCESSIBILITY, Brand.GENERIC).first().label)
    }

    @Test
    fun `accessibility connect returns only for pending accessibility guide`() {
        assertTrue(shouldReturnOnAccessibilityConnect(GuideKind.ACCESSIBILITY))
        assertTrue(shouldReturnOnAccessibilityConnect(GuideKind.RESTART))
        assertFalse(shouldReturnOnAccessibilityConnect(GuideKind.USAGE))
    }

    // A stopped service is still on in Settings: the switch goes off first, then on again
    @Test
    fun `restart turns the switch off before on`() = Brand.entries.forEach { b ->
        val toggles = guideSteps(GuideKind.RESTART, b).filter { it.action == StepAction.TOGGLE }
        assertEquals("$b", listOf(true, false), toggles.map { it.turnsOff })
    }

    // Android asks "Turn off DoomPet?" (Pixel, Android 16, 2026-11-21); a guide that skips it leaves the switch on
    @Test
    fun `restart confirms turning off right after the switch`() = Brand.entries.forEach { b ->
        val steps = guideSteps(GuideKind.RESTART, b)
        val off = steps.indexOfFirst { it.turnsOff }
        assertEquals("$b", GuideStep(R.string.guide_restart_confirm_off, StepAction.CONFIRM, R.string.guide_button_turn_off), steps[off + 1])
    }

    @Test
    fun `only the restart guide turns a switch off`() = listOf(GuideKind.USAGE, GuideKind.ACCESSIBILITY).forEach { k ->
        Brand.entries.forEach { b -> assertTrue("$k/$b", guideSteps(k, b).none { it.turnsOff }) }
    }

    @Test
    fun `restart reaches our row the brand's way and confirms with the dialog's button`() {
        assertEquals(R.string.guide_row_downloaded_apps, guideSteps(GuideKind.RESTART, Brand.XIAOMI).first().label)
        assertEquals(R.string.guide_row_installed_apps, guideSteps(GuideKind.RESTART, Brand.SAMSUNG).first().label)
        assertEquals(GuideStep(R.string.guide_xiaomi_accessibility_4, StepAction.CONFIRM, R.string.guide_button_ok), guideSteps(GuideKind.RESTART, Brand.XIAOMI).last())
        assertEquals(GuideStep(R.string.guide_generic_accessibility_3, StepAction.CONFIRM, R.string.guide_button_allow), guideSteps(GuideKind.RESTART, Brand.GENERIC).last())
    }

    // The phone stopped it once and will again: after the restart, makers that stop services get their steps
    @Test
    fun `keep running follows a restart only on makers that stop services`() {
        assertTrue(keepRunningAfter(GuideKind.RESTART, Brand.XIAOMI))
        assertTrue(keepRunningAfter(GuideKind.RESTART, Brand.SAMSUNG))
        assertFalse(keepRunningAfter(GuideKind.RESTART, Brand.GENERIC))
        assertFalse(keepRunningAfter(GuideKind.ACCESSIBILITY, Brand.XIAOMI))
        assertFalse(keepRunningAfter(null, Brand.XIAOMI))
    }

    @Test
    fun `accessibility connect without pending guide does not return`() =
        assertFalse(shouldReturnOnAccessibilityConnect(null))

    @Test
    fun `direct mode finishes after Settings opened unless it is in PiP`() {
        assertFalse(directModeShouldFinish(leavingForSettings = false, inPip = false))
        assertFalse(directModeShouldFinish(leavingForSettings = true, inPip = true))
        assertTrue(directModeShouldFinish(leavingForSettings = true, inPip = false))
        assertFalse(directModeShouldFinish(leavingForSettings = false, inPip = true))
    }
}
