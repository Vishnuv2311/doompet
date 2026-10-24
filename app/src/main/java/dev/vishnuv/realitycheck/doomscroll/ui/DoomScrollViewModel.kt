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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DoomScrollUiState(
    val serviceEnabled: Boolean = false,
    val settings: DoomScrollSettings = DoomScrollSettings(),
    val todayTotal: Int = 0,
    val perApp: Map<String, Int> = emptyMap(),
    val animalState: AnimalState = AnimalState(0, false),
)

@HiltViewModel
class DoomScrollViewModel @Inject constructor(
    counts: ReelCountRepository,
    private val settingsRepository: DoomScrollSettingsRepository,
) : ViewModel() {

    private val today = startOfDay(System.currentTimeMillis())
    private val serviceEnabled = MutableStateFlow(false)

    val uiState: StateFlow<DoomScrollUiState> = combine(
        serviceEnabled,
        settingsRepository.settings,
        counts.observeDay(today),
    ) { enabled, settings, rows ->
        val perApp = rows.filter { it.count > 0 }.associate { it.packageName to it.count }
        val total = perApp.values.sum()
        DoomScrollUiState(
            serviceEnabled = enabled,
            settings = settings,
            todayTotal = total,
            perApp = perApp,
            animalState = AnimalHealth.state(total, settings.dailyLimit, settings.diedOnDay, today),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DoomScrollUiState())

    fun setLimit(value: Int) = viewModelScope.launch { settingsRepository.setDailyLimit(value) }

    fun setAppEnabled(packageName: String, value: Boolean) =
        viewModelScope.launch { settingsRepository.setAppEnabled(packageName, value) }

    fun setAnimal(animal: Animal) = viewModelScope.launch { settingsRepository.setAnimal(animal) }

    fun setEnabled(value: Boolean) = viewModelScope.launch { settingsRepository.setEnabled(value) }

    // The screen checks Accessibility settings on every resume; Android can switch the service off after updates
    fun refreshServiceEnabled(enabled: Boolean) {
        serviceEnabled.value = enabled
    }
}
