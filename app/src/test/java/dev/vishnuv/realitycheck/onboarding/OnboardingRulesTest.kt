package dev.vishnuv.realitycheck.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingRulesTest {

    @Test
    fun `installedReelApps keeps supported order`() = assertEquals(
        listOf("com.google.android.youtube", "com.instagram.android"),
        installedReelApps { it in setOf("com.instagram.android", "com.google.android.youtube", "com.whatsapp") },
    )

    @Test
    fun `canContinueApps with nothing installed`() = assertTrue(canContinueApps(emptyList(), emptySet()))

    @Test
    fun `canContinueApps needs one installed app ticked`() {
        val installed = listOf("com.instagram.android")
        assertFalse(canContinueApps(installed, setOf("com.snapchat.android")))
        assertTrue(canContinueApps(installed, setOf("com.instagram.android")))
    }

    @Test
    fun `parseCustomLimit cases`() {
        assertEquals(40, parseCustomLimit(" 40 "))
        assertEquals(5, parseCustomLimit("5"))
        assertEquals(500, parseCustomLimit("500"))
        listOf("", "abc", "4", "0", "501", "-10", "3.5").forEach { assertNull(it, parseCustomLimit(it)) }
    }

    @Test
    fun `permissions continue only when required granted`() {
        val all = OnboardingPermission.entries.associateWith { true }
        assertTrue(canContinuePermissions(all + (OnboardingPermission.ACCESSIBILITY to false) + (OnboardingPermission.BATTERY to false)))
        assertFalse(canContinuePermissions(all + (OnboardingPermission.NOTIFICATIONS to false)))
    }

    @Test
    fun `missing map entries count as not granted`() = assertFalse(canContinuePermissions(emptyMap()))

    @Test
    fun `confirm only when accessibility missing`() {
        assertTrue(needsAccessibilityConfirm(mapOf(OnboardingPermission.ACCESSIBILITY to false)))
        assertFalse(needsAccessibilityConfirm(mapOf(OnboardingPermission.ACCESSIBILITY to true)))
    }
}
