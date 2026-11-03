package dev.vishnuv.realitycheck.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.scene.SceneRef
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settings by preferencesDataStore("settings")

// The picked scene and how many of its frames show ("Frames shown", saved per scene; null: all of them).
// edition: goes up when an installed scene gets new files, which leaves its ref the same.
data class PickedScene(val ref: SceneRef, val framesShown: Int?, val edition: Int)

@Singleton
class SettingsRepository @Inject constructor(@ApplicationContext private val context: Context) {
    val dailyLimit: Flow<Int> = context.settings.data.map { it[DAILY_LIMIT] ?: DEFAULT_LIMIT }

    val scene: Flow<SceneRef> = context.settings.data.map { SceneRef.decode(it[SCENE]) }

    val picked: Flow<PickedScene> = context.settings.data.map {
        val ref = SceneRef.decode(it[SCENE])
        PickedScene(ref, it[framesShownKey(ref)], it[SCENE_EDITION] ?: 0)
    }

    // An installed scene has new files. A whole remake has different frames, so its "Frames shown" no longer applies.
    suspend fun sceneReplaced(ref: SceneRef, clearFramesShown: Boolean) {
        context.settings.edit {
            it[SCENE_EDITION] = (it[SCENE_EDITION] ?: 0) + 1
            if (clearFramesShown) it.remove(framesShownKey(ref))
        }
    }

    suspend fun framesShown(ref: SceneRef): Int? = context.settings.data.first()[framesShownKey(ref)]

    suspend fun setFramesShown(ref: SceneRef, frames: Int?) {
        context.settings.edit { if (frames == null) it.remove(framesShownKey(ref)) else it[framesShownKey(ref)] = frames }
    }

    // Living scenes keep moving all the time (about 2 fps), not only for 10 s after each reel
    val livingAlwaysOn: Flow<Boolean> = context.settings.data.map { it[LIVING_ALWAYS_ON] ?: false }

    suspend fun setLivingAlwaysOn(on: Boolean) {
        context.settings.edit { it[LIVING_ALWAYS_ON] = on }
    }

    val themeMode: Flow<ThemeMode> = context.settings.data.map { ThemeMode.decode(it[THEME_MODE]) }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settings.edit { it[THEME_MODE] = mode.name }
    }

    suspend fun setScene(ref: SceneRef) {
        context.settings.edit { it[SCENE] = ref.encode() }
    }

    suspend fun setDailyLimit(value: Int) {
        context.settings.edit { it[DAILY_LIMIT] = value.coerceIn(MIN_LIMIT, MAX_LIMIT) }
    }

    companion object {
        const val DEFAULT_LIMIT = 30
        const val MIN_LIMIT = 1
        const val MAX_LIMIT = 500
        private val DAILY_LIMIT = intPreferencesKey("daily_limit")
        private val SCENE = stringPreferencesKey("scene")
        private val SCENE_EDITION = intPreferencesKey("scene_edition")
        private val THEME_MODE = stringPreferencesKey("theme_mode")
        private val LIVING_ALWAYS_ON = booleanPreferencesKey("living_always_on")
        private fun framesShownKey(ref: SceneRef) = intPreferencesKey("frames_shown:${ref.encode()}")
    }
}
