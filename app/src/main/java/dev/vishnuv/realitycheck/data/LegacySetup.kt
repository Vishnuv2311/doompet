package dev.vishnuv.realitycheck.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.vishnuv.realitycheck.scene.SceneRef
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

// What the first release left in its own DataStore (`doom_scroll_settings`), a different file from the
// rebuild's `settings`. A user updating from it keeps their pet, limit and theme.
data class LegacySetup(
    val completed: Boolean,
    val dailyLimit: Int?,
    val animal: String?,
    val themeMode: String?,
)

// What to copy into the rebuild's settings; null leaves that setting as it is
data class LegacyImport(val limit: Int?, val scene: SceneRef?, val theme: ThemeMode?)

// The first release had four pets, named like the rebuild's built-in scenes
private val LEGACY_ANIMALS = setOf("CAT", "DOG", "BUNNY", "PANDA")
private const val LEGACY_DEFAULT_ANIMAL = "CAT"

fun LegacySetup.toImport(): LegacyImport = LegacyImport(
    limit = dailyLimit?.coerceIn(SettingsRepository.MIN_LIMIT, SettingsRepository.MAX_LIMIT),
    // The first release wrote its pet only when the user changed it; its default was the cat
    scene = when {
        animal != null -> animal.takeIf { it in LEGACY_ANIMALS }?.let { SceneRef.BuiltIn(it) }
        completed -> SceneRef.BuiltIn(LEGACY_DEFAULT_ANIMAL)
        else -> null
    },
    // No SYSTEM fallback: an unknown value must not overwrite what the rebuild already has
    theme = ThemeMode.entries.firstOrNull { it.name == themeMode },
)

fun legacySetupFile(filesDir: File): File = File(filesDir, "datastore/doom_scroll_settings.preferences_pb")

private val COMPLETED = booleanPreferencesKey("onboarding_completed")
private val DAILY_LIMIT = intPreferencesKey("daily_limit")
private val ANIMAL = stringPreferencesKey("animal")
private val THEME_MODE = stringPreferencesKey("theme_mode")

// Reads the first release's file without writing to it. Null when it isn't there or can't be read.
suspend fun readLegacySetup(file: File): LegacySetup? {
    if (!file.exists()) return null
    val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    return try {
        withContext(Dispatchers.IO) {
            val store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
            val prefs = store.data.first()
            LegacySetup(
                completed = prefs[COMPLETED] ?: false,
                dailyLimit = prefs[DAILY_LIMIT],
                animal = prefs[ANIMAL],
                themeMode = prefs[THEME_MODE],
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    } finally {
        scope.cancel()
    }
}
