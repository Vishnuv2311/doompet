package dev.vishnuv.realitycheck.onboarding

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

// Shares the app's single Preferences DataStore with Doom Scroll settings
@Singleton
class OnboardingRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    val completed: Flow<Boolean> = dataStore.data.map { it[COMPLETED] ?: false }
    val started: Flow<Boolean> = dataStore.data.map { it[STARTED] ?: false }
    val status: Flow<OnboardingStatus> = dataStore.data.map { OnboardingStatus(it[COMPLETED] ?: false, it[STARTED] ?: false) }

    suspend fun markCompleted() = dataStore.edit { it[COMPLETED] = true }

    suspend fun markStarted() = dataStore.edit { it[STARTED] = true }

    private companion object {
        val COMPLETED = booleanPreferencesKey("onboarding_completed")
        val STARTED = booleanPreferencesKey("onboarding_started")
    }
}

data class OnboardingStatus(val completed: Boolean, val started: Boolean)

// Users upgrading from a version without onboarding already set the app up; don't walk them through it again.
// Someone who got past Welcome may have granted those two inside onboarding, so they finish it instead.
fun shouldShowOnboarding(completed: Boolean, started: Boolean, hasUsageAccess: Boolean, hasOverlay: Boolean): Boolean =
    !completed && (started || !(hasUsageAccess && hasOverlay))
