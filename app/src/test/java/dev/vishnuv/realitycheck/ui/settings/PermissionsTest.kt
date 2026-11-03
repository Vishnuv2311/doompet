package dev.vishnuv.realitycheck.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionsTest {
    @Test fun accessibilityRowCopy() {
        val row = accessibilityRow(on = false, name = "Cat") {}
        assertEquals("Accessibility", row.title)
        assertEquals("Counts reels for Cat", row.subtitle)
        assertFalse(row.on)
    }

    @Test fun labels() {
        assertEquals("Accessibility, on. Counts reels for Cat", accessibilityRow(true, "Cat") {}.label)
        assertEquals("Accessibility, off. Counts reels for Cat. Turn on", accessibilityRow(false, "Cat") {}.label)
    }

    @Test fun privacyUrlIsHttps() = assertTrue(PRIVACY_POLICY_URL.startsWith("https://"))

    // Owner, 3 Nov: the hosted policy
    @Test fun privacyUrlIsTheHostedPolicy() = assertEquals("https://doompet.web.app/privacy", PRIVACY_POLICY_URL)
}
