package dev.vishnuv.realitycheck.doomscroll.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import dev.vishnuv.realitycheck.doomscroll.Animal
import dev.vishnuv.realitycheck.doomscroll.AnimalHealth
import dev.vishnuv.realitycheck.doomscroll.detect.Detectors
import dev.vishnuv.realitycheck.doomscroll.service.DEFAULT_ANIMAL_DP
import dev.vishnuv.realitycheck.doomscroll.service.MAX_ANIMAL_DP
import dev.vishnuv.realitycheck.doomscroll.service.MIN_ANIMAL_DP
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class DoomScrollSettings(
    val enabled: Boolean = true,
    val dailyLimit: Int = AnimalHealth.DEFAULT_LIMIT,
    val enabledApps: Set<String> = Detectors.SUPPORTED,
    val animal: Animal = Animal.CAT,
    val animalX: Int? = null,
    val animalY: Int? = null,
    val animalSizeDp: Int = DEFAULT_ANIMAL_DP,
    val diedOnDay: Long? = null,
)

@Singleton
class DoomScrollSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    val settings: Flow<DoomScrollSettings> = dataStore.data.map(::map)

    suspend fun setEnabled(value: Boolean) = dataStore.edit { it[ENABLED] = value }

    suspend fun setDailyLimit(value: Int) = dataStore.edit { it[DAILY_LIMIT] = value.coerceIn(AnimalHealth.LIMIT_RANGE) }

    // A limit above today's damage revives a pet that died today; one at or below it leaves death as it is
    suspend fun setDailyLimit(value: Int, todayDamage: Int) = dataStore.edit {
        val limit = value.coerceIn(AnimalHealth.LIMIT_RANGE)
        it[DAILY_LIMIT] = limit
        if (todayDamage < limit) it.remove(DIED_ON_DAY)
    }

    suspend fun setAppEnabled(packageName: String, value: Boolean) = dataStore.edit {
        val disabled = it[DISABLED_APPS].orEmpty()
        it[DISABLED_APPS] = if (value) disabled - packageName else disabled + packageName
    }

    suspend fun setAnimal(animal: Animal) = dataStore.edit { it[ANIMAL] = animal.name }

    suspend fun setAnimalPosition(x: Int, y: Int) = dataStore.edit {
        it[ANIMAL_X] = x
        it[ANIMAL_Y] = y
    }

    suspend fun setAnimalSize(dp: Int) = dataStore.edit { it[ANIMAL_SIZE_DP] = dp.coerceIn(MIN_ANIMAL_DP, MAX_ANIMAL_DP) }

    suspend fun setDiedOnDay(day: Long?) = dataStore.edit {
        if (day == null) it.remove(DIED_ON_DAY) else it[DIED_ON_DAY] = day
    }

    companion object {
        private val ENABLED = booleanPreferencesKey("enabled")
        private val DAILY_LIMIT = intPreferencesKey("daily_limit")
        // Stored as the disabled set so newly supported apps start enabled
        private val DISABLED_APPS = stringSetPreferencesKey("disabled_apps")
        private val ANIMAL = stringPreferencesKey("animal")
        private val ANIMAL_X = intPreferencesKey("animal_x")
        private val ANIMAL_Y = intPreferencesKey("animal_y")
        private val ANIMAL_SIZE_DP = intPreferencesKey("animal_size_dp")
        private val DIED_ON_DAY = longPreferencesKey("died_on_day")

        fun map(prefs: Preferences) = DoomScrollSettings(
            enabled = prefs[ENABLED] ?: true,
            dailyLimit = prefs[DAILY_LIMIT] ?: AnimalHealth.DEFAULT_LIMIT,
            enabledApps = Detectors.SUPPORTED - prefs[DISABLED_APPS].orEmpty(),
            animal = Animal.entries.firstOrNull { it.name == prefs[ANIMAL] } ?: Animal.CAT,
            animalX = prefs[ANIMAL_X],
            animalY = prefs[ANIMAL_Y],
            animalSizeDp = prefs[ANIMAL_SIZE_DP] ?: DEFAULT_ANIMAL_DP,
            diedOnDay = prefs[DIED_ON_DAY],
        )
    }
}
