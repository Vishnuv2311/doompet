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
import kotlinx.coroutines.flow.map

private val Context.settings by preferencesDataStore("settings")

@Singleton
class SettingsRepository @Inject constructor(@ApplicationContext private val context: Context) {
    val dailyLimit: Flow<Int> = context.settings.data.map { it[DAILY_LIMIT] ?: DEFAULT_LIMIT }

    val scene: Flow<SceneRef> = context.settings.data.map { SceneRef.decode(it[SCENE]) }

    // Living scenes keep moving all the time (about 2 fps), not only for 10 s after each reel
    val livingAlwaysOn: Flow<Boolean> = context.settings.data.map { it[LIVING_ALWAYS_ON] ?: false }

    suspend fun setLivingAlwaysOn(on: Boolean) {
        context.settings.edit { it[LIVING_ALWAYS_ON] = on }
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
        private val LIVING_ALWAYS_ON = booleanPreferencesKey("living_always_on")
    }
}
