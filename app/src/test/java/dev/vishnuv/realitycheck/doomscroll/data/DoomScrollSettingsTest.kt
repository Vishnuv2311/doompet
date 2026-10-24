package dev.vishnuv.realitycheck.doomscroll.data

import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import dev.vishnuv.realitycheck.doomscroll.Animal
import dev.vishnuv.realitycheck.doomscroll.detect.Detectors
import org.junit.Assert.assertEquals
import org.junit.Test

class DoomScrollSettingsTest {

    @Test
    fun `empty prefs map to defaults`() {
        val s = DoomScrollSettingsRepository.map(emptyPreferences())
        assertEquals(30, s.dailyLimit)
        assertEquals(Animal.CAT, s.animal)
        assertEquals(Detectors.SUPPORTED, s.enabledApps)
        assertEquals(null, s.diedOnDay)
        assertEquals(true, s.enabled)
        assertEquals(112, s.animalSizeDp)
    }

    @Test
    fun `stored values round trip through map`() {
        val prefs = mutablePreferencesOf(
            intPreferencesKey("daily_limit") to 12,
            stringPreferencesKey("animal") to "PANDA",
            stringSetPreferencesKey("disabled_apps") to setOf("com.snapchat.android"),
            longPreferencesKey("died_on_day") to 99L,
            intPreferencesKey("animal_x") to 10,
            intPreferencesKey("animal_y") to 20,
            intPreferencesKey("animal_size_dp") to 180,
        )
        val s = DoomScrollSettingsRepository.map(prefs)
        assertEquals(12, s.dailyLimit)
        assertEquals(Animal.PANDA, s.animal)
        assertEquals(Detectors.SUPPORTED - "com.snapchat.android", s.enabledApps)
        assertEquals(99L, s.diedOnDay)
        assertEquals(10 to 20, s.animalX to s.animalY)
        assertEquals(180, s.animalSizeDp)
    }

    @Test
    fun `unknown animal name falls back to cat`() {
        val s = DoomScrollSettingsRepository.map(mutablePreferencesOf(stringPreferencesKey("animal") to "DRAGON"))
        assertEquals(Animal.CAT, s.animal)
    }
}
