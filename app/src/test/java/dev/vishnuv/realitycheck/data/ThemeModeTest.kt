package dev.vishnuv.realitycheck.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeModeTest {
    @Test fun knownNamesDecode() {
        assertEquals(ThemeMode.DARK, ThemeMode.decode("DARK"))
        assertEquals(ThemeMode.LIGHT, ThemeMode.decode("LIGHT"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.decode("SYSTEM"))
    }

    @Test fun missingOrUnknownIsSystem() {
        assertEquals(ThemeMode.SYSTEM, ThemeMode.decode(null))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.decode("nonsense"))
    }
}
