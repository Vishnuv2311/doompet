package dev.vishnuv.realitycheck.doomscroll.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vishnuv.realitycheck.doomscroll.Animal
import dev.vishnuv.realitycheck.doomscroll.AnimalHealth
import dev.vishnuv.realitycheck.doomscroll.AnimalState
import dev.vishnuv.realitycheck.doomscroll.data.DoomScrollSettings
import dev.vishnuv.realitycheck.doomscroll.data.DoomScrollSettingsRepository
import dev.vishnuv.realitycheck.doomscroll.data.ReelCountRepository
import dev.vishnuv.realitycheck.util.startOfDay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DoomScrollUiState(
    val serviceEnabled: Boolean = false,
    val settings: DoomScrollSettings = DoomScrollSettings(),
    val todayTotal: Int = 0,
    // Pace-weighted hits today; the daily limit is spent by this, not by todayTotal
    val todayDamage: Int = 0,
    val perApp: Map<String, Int> = emptyMap(),
    val animalState: AnimalState = AnimalState(0, false),
)

@HiltViewModel
class DoomScrollViewModel @Inject constructor(
    private val counts: ReelCountRepository,
    private val settingsRepository: DoomScrollSettingsRepository,
) : ViewModel() {

    // The accessibility service keeps the process alive overnight, so "today" moves on each resume
    private val today = MutableStateFlow(startOfDay(System.currentTimeMillis()))
    private val serviceEnabled = MutableStateFlow(false)

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<DoomScrollUiState> = today.flatMapLatest { day ->
        combine(serviceEnabled, settingsRepository.settings, counts.observeDay(day)) { enabled, settings, rows ->
            val counted = rows.filter { it.count > 0 }
            val perApp = counted.associate { it.packageName to it.count }
            val damage = counted.sumOf { it.damage }
            DoomScrollUiState(
                serviceEnabled = enabled,
                settings = settings,
                todayTotal = perApp.values.sum(),
                todayDamage = damage,
                perApp = perApp,
                animalState = AnimalHealth.state(damage, settings.dailyLimit, settings.diedOnDay, day),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DoomScrollUiState())

    // Damage is read fresh, not from uiState, which may not be collected
    fun setLimit(value: Int) = viewModelScope.launch {
        settingsRepository.setDailyLimit(value, todayDamage = counts.totals(startOfDay(System.currentTimeMillis())).damage)
    }

    fun setAppEnabled(packageName: String, value: Boolean) =
        viewModelScope.launch { settingsRepository.setAppEnabled(packageName, value) }

    fun setAnimal(animal: Animal) = viewModelScope.launch { settingsRepository.setAnimal(animal) }

    fun setEnabled(value: Boolean) = viewModelScope.launch { settingsRepository.setEnabled(value) }

    // The screen checks Accessibility settings on every resume; Android can switch the service off after updates
    fun refreshServiceEnabled(enabled: Boolean) {
        serviceEnabled.value = enabled
        today.value = startOfDay(System.currentTimeMillis())
    }
}
