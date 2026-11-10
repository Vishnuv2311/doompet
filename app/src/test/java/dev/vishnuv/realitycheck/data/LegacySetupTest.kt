package dev.vishnuv.realitycheck.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.vishnuv.realitycheck.scene.SceneRef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LegacySetupTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun readsCompletedSetup() = runBlocking {
        val file = File(tmp.root, "doom_scroll_settings.preferences_pb")
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
        store.edit {
            it[booleanPreferencesKey("onboarding_completed")] = true
            it[intPreferencesKey("daily_limit")] = 45
            it[stringPreferencesKey("animal")] = "PANDA"
            it[stringPreferencesKey("theme_mode")] = "DARK"
        }
        scope.cancel()
        assertEquals(LegacySetup(true, 45, "PANDA", "DARK"), readLegacySetup(file))
    }

    @Test fun missingFileIsNull() = runBlocking {
        assertNull(readLegacySetup(File(tmp.root, "nothing.preferences_pb")))
    }

    @Test fun corruptFileIsNull() = runBlocking {
        val file = tmp.newFile("doom_scroll_settings.preferences_pb")
        file.writeText("not a proto")
        assertNull(readLegacySetup(file))
    }

    // The first release kept the cat without writing it (DoomScrollSettings.animal defaults to CAT), so a finished
    // setup with no pet stored is a cat, not the rebuild's new default
    @Test fun aFinishedSetupWithNoPetStoredKeepsTheCat() {
        assertEquals(SceneRef.BuiltIn("CAT"), LegacySetup(true, null, null, null).toImport().scene)
    }

    @Test fun importMapsPetLimitTheme() {
        assertEquals(
            LegacyImport(45, SceneRef.BuiltIn("PANDA"), ThemeMode.DARK),
            LegacySetup(true, 45, "PANDA", "DARK").toImport(),
        )
    }

    @Test fun importDropsUnknownsAndClamps() {
        assertEquals(
            LegacyImport(500, null, null),
            LegacySetup(true, 9000, "FOX", "PURPLE").toImport(),
        )
        assertEquals(LegacyImport(null, null, null), LegacySetup(false, null, null, null).toImport())
        // No pet stored on a finished setup is the first release's default cat
        assertEquals(LegacyImport(1, SceneRef.BuiltIn("CAT"), ThemeMode.SYSTEM), LegacySetup(true, -5, null, "SYSTEM").toImport())
    }

    @Test fun legacySetupFileIsInDatastoreDir() {
        assertEquals(
            File(tmp.root, "datastore/doom_scroll_settings.preferences_pb"),
            legacySetupFile(tmp.root),
        )
    }
}
