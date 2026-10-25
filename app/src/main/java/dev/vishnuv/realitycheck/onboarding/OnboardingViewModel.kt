package dev.vishnuv.realitycheck.onboarding

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vishnuv.realitycheck.doomscroll.Animal
import dev.vishnuv.realitycheck.doomscroll.AnimalHealth
import dev.vishnuv.realitycheck.doomscroll.data.DoomScrollSettingsRepository
import dev.vishnuv.realitycheck.doomscroll.detect.Detectors
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class OnboardingStep { WELCOME, APPS, LIMIT, PERMISSIONS, DONE }

sealed interface NotificationAction {
    data object Request : NotificationAction
    // After one denial Android may stop showing the dialog, so send the user to the app's notification settings
    data object OpenSettings : NotificationAction
}

data class OnboardingUiState(
    val step: OnboardingStep = OnboardingStep.WELCOME,
    val installedApps: List<String> = emptyList(),
    val enabledApps: Set<String> = Detectors.SUPPORTED,
    val limit: Int = AnimalHealth.DEFAULT_LIMIT,
    val animal: Animal = Animal.CAT,
    val granted: Map<OnboardingPermission, Boolean> = emptyMap(),
    val notificationDenied: Boolean = false,
) {
    val canContinue: Boolean
        get() = when (step) {
            OnboardingStep.APPS -> canContinueApps(installedApps, enabledApps)
            OnboardingStep.PERMISSIONS -> canContinuePermissions(granted)
            else -> true
        }
}

private data class Choices(val enabledApps: Set<String>, val limit: Int, val animal: Animal)

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val settings: DoomScrollSettingsRepository,
    private val onboarding: OnboardingRepository,
    installedApps: InstalledApps,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val installed = installedReelApps(installedApps::isInstalled)
    private val step = savedStateHandle.getStateFlow(KEY_STEP, OnboardingStep.WELCOME)

    // Choices are held here so the screen updates instantly; each change is also written to DataStore
    private val choices = MutableStateFlow(Choices(Detectors.SUPPORTED, AnimalHealth.DEFAULT_LIMIT, Animal.CAT))
    private var userChanged = false
    private val granted = MutableStateFlow<Map<OnboardingPermission, Boolean>>(emptyMap())
    private val notificationDenied = MutableStateFlow(false)

    val uiState: StateFlow<OnboardingUiState> =
        combine(step, choices, granted, notificationDenied) { step, choices, granted, denied ->
            OnboardingUiState(step, installed, choices.enabledApps, choices.limit, choices.animal, granted, denied)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, OnboardingUiState(step = step.value, installedApps = installed))

    internal val loaded: Job = viewModelScope.launch {
        val saved = settings.settings.first()
        // Loading races the first taps; never overwrite something the user already picked
        if (!userChanged) choices.value = Choices(saved.enabledApps, saved.dailyLimit, saved.animal)
    }

    fun next(): Job {
        val from = step.value
        val entries = OnboardingStep.entries
        savedStateHandle[KEY_STEP] = entries[(from.ordinal + 1).coerceAtMost(entries.lastIndex)]
        return viewModelScope.launch { if (from == OnboardingStep.WELCOME) onboarding.markStarted() }
    }

    fun back(): Boolean {
        if (step.value == OnboardingStep.WELCOME) return false
        savedStateHandle[KEY_STEP] = OnboardingStep.entries[step.value.ordinal - 1]
        return true
    }

    fun toggleApp(pkg: String): Job {
        val enable = pkg !in choices.value.enabledApps
        update { it.copy(enabledApps = if (enable) it.enabledApps + pkg else it.enabledApps - pkg) }
        return viewModelScope.launch { settings.setAppEnabled(pkg, enable) }
    }

    fun pickLimit(value: Int): Job {
        val limit = value.coerceIn(AnimalHealth.LIMIT_RANGE)
        update { it.copy(limit = limit) }
        return viewModelScope.launch { settings.setDailyLimit(limit) }
    }

    /** Applies the custom field's number if it is a valid limit; null (nothing saved) otherwise. */
    fun pickCustom(text: String): Job? = parseCustomLimit(text)?.let(::pickLimit)

    fun pickAnimal(animal: Animal): Job {
        update { it.copy(animal = animal) }
        return viewModelScope.launch { settings.setAnimal(animal) }
    }

    fun refreshPermissions(granted: Map<OnboardingPermission, Boolean>) {
        this.granted.value = granted
    }

    fun allowNotifications(): NotificationAction =
        if (notificationDenied.value) NotificationAction.OpenSettings else NotificationAction.Request

    fun onNotificationResult(granted: Boolean) {
        if (!granted) notificationDenied.value = true
    }

    fun finish(): Job = viewModelScope.launch { onboarding.markCompleted() }

    private fun update(change: (Choices) -> Choices) {
        userChanged = true
        choices.value = change(choices.value)
    }

    private companion object {
        const val KEY_STEP = "step"
    }
}
