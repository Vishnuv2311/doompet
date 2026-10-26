package dev.vishnuv.realitycheck.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.overlay.SceneChoice
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settings by preferencesDataStore("settings")

@Singleton
class SettingsRepository @Inject constructor(@ApplicationContext private val context: Context) {
    val dailyLimit: Flow<Int> = context.settings.data.map { it[DAILY_LIMIT] ?: DEFAULT_LIMIT }

    val scene: Flow<SceneChoice> = context.settings.data.map { SceneChoice.from(it[SCENE]) }

    suspend fun setScene(choice: SceneChoice) {
        context.settings.edit { it[SCENE] = choice.name }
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
    }
}
