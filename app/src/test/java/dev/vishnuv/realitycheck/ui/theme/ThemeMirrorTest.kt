package dev.vishnuv.realitycheck.ui.theme

import dev.vishnuv.realitycheck.data.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeMirrorTest {
    @Test fun darkForEveryMode() {
        assertTrue(ThemeMode.DARK.darkFor(systemDark = false)); assertFalse(ThemeMode.LIGHT.darkFor(systemDark = true))
        assertTrue(ThemeMode.SYSTEM.darkFor(true)); assertFalse(ThemeMode.SYSTEM.darkFor(false))
    }

    @Test fun windowColourFollowsForcedMode() {
        assertEquals(0xFF0F0D0C.toInt(), windowBackground(ThemeMode.DARK.darkFor(systemDark = false)))
        assertEquals(0xFFFFFFFF.toInt(), windowBackground(ThemeMode.LIGHT.darkFor(systemDark = true)))
    }
}
