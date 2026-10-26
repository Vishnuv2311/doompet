package dev.vishnuv.realitycheck

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.runtime.Composable
import com.android.tools.screenshot.PreviewTest
import dev.vishnuv.realitycheck.data.model.AppInfo
import dev.vishnuv.realitycheck.data.model.TrackedApp
import dev.vishnuv.realitycheck.data.repository.ThemeMode
import dev.vishnuv.realitycheck.doomscroll.Animal
import dev.vishnuv.realitycheck.doomscroll.AnimalHealth
import dev.vishnuv.realitycheck.doomscroll.AnimalState
import dev.vishnuv.realitycheck.doomscroll.detect.Detectors
import dev.vishnuv.realitycheck.doomscroll.ui.DoomScrollPreview
import dev.vishnuv.realitycheck.doomscroll.ui.DoomScrollUiState
import dev.vishnuv.realitycheck.onboarding.OnboardingStep
import dev.vishnuv.realitycheck.onboarding.OnboardingUiState
import dev.vishnuv.realitycheck.onboarding.ui.AppsStep
import dev.vishnuv.realitycheck.onboarding.ui.LimitStep
import dev.vishnuv.realitycheck.onboarding.ui.WelcomeStep
import dev.vishnuv.realitycheck.settings.ui.SettingsContent
import dev.vishnuv.realitycheck.stats.StatsRange
import dev.vishnuv.realitycheck.stats.ui.StatsContent
import dev.vishnuv.realitycheck.stats.ui.previewStats
import dev.vishnuv.realitycheck.ui.components.RcBottomBarItem
import dev.vishnuv.realitycheck.ui.screens.applist.AppListScreenContent
import dev.vishnuv.realitycheck.ui.screens.applist.SortOption
import dev.vishnuv.realitycheck.ui.screens.applist.sampleAppInfo
import dev.vishnuv.realitycheck.ui.screens.config.ConfigScreenContent
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme

// Midday UTC on a fixed Monday, so the chart's day labels don't change with the date or time zone
private const val STATS_NOW = 1_793_016_000_000L

@PreviewTest
@FormFactorPreviews
@Composable
fun AppListScreenTest() {
    DoomPetTheme {
        AppListScreenContent(
            apps = sampleAppInfo,
            searchQuery = "",
            sortOption = SortOption.USAGE,
            isLoading = false,
            onAppClick = {},
            onSearchQueryChanged = {},
            onSortOptionChanged = {},
        )
    }
}

@PreviewTest
@FormFactorPreviews
@Composable
fun ConfigScreenTest() {
    DoomPetTheme {
        ConfigScreenContent(
            trackedApp = TrackedApp(
                packageName = "com.app1",
                limitMinutes = 60,
                motivationalText = "",
                imageUri = null,
                isTrackingEnabled = true,
            ),
            appInfo = AppInfo(
                name = "App 1",
                packageName = "com.app1",
                usageTimeMillis = 1000 * 60 * 75,
                limitMinutes = 60,
                isTrackingEnabled = true,
            ),
            isExistingTimer = true,
            onBack = {},
            onEditOverlay = {},
            onUpdateLimit = {},
            onRemoveTimer = {},
            onSaveConfig = {},
        )
    }
}

@PreviewTest
@FormFactorPreviews
@Composable
fun DoomScrollScreenTest() {
    DoomScrollPreview(
        DoomScrollUiState(
            serviceEnabled = true,
            todayTotal = 18,
            todayDamage = 22,
            perApp = mapOf("com.instagram.android" to 12, "com.google.android.youtube" to 6),
            animalState = AnimalState(stage = 2, dead = false),
        )
    )
}

@PreviewTest
@FormFactorPreviews
@Composable
fun DoomScrollServiceOffTest() {
    DoomScrollPreview(DoomScrollUiState(serviceEnabled = false))
}

@PreviewTest
@FormFactorPreviews
@Composable
fun StatsScreenTest() {
    DoomPetTheme { StatsContent(previewStats(StatsRange.WEEK, withApps = true, now = STATS_NOW), onRangeChange = {}, onSelectApp = {}) }
}

@PreviewTest
@FormFactorPreviews
@Composable
fun StatsMonthTest() {
    val state = previewStats(StatsRange.MONTH, withApps = true, now = STATS_NOW).copy(selectedApp = "com.instagram.android")
    DoomPetTheme { StatsContent(state, onRangeChange = {}, onSelectApp = {}) }
}

@PreviewTest
@FormFactorPreviews
@Composable
fun SettingsScreenTest() {
    DoomPetTheme { SettingsContent(ThemeMode.SYSTEM, onThemeModeChange = {}) }
}

@PreviewTest
@FormFactorPreviews
@Composable
fun OnboardingWelcomeTest() {
    DoomPetTheme { WelcomeStep(Animal.CAT, onStart = {}) }
}

@PreviewTest
@FormFactorPreviews
@Composable
fun OnboardingAppsTest() {
    val state = OnboardingUiState(step = OnboardingStep.APPS, installedApps = Detectors.SUPPORTED.toList())
    DoomPetTheme { AppsStep(state, stepLabel = "Step 1 of 3", onToggle = {}, onContinue = {}) }
}

@PreviewTest
@FormFactorPreviews
@Composable
fun OnboardingLimitTest() {
    val state = OnboardingUiState(step = OnboardingStep.LIMIT, limit = AnimalHealth.DEFAULT_LIMIT)
    DoomPetTheme {
        LimitStep(state, stepLabel = "Step 2 of 3", onPickLimit = {}, onPickCustom = {}, onPickAnimal = {}, onContinue = {})
    }
}

// The tab shell: bottom bar on the phone, rail on the wider windows
@PreviewTest
@FormFactorPreviews
@Composable
fun AppShellTest() {
    DoomPetTheme {
        AppNavigationSuite(
            items = listOf(
                RcBottomBarItem("App Limits", Icons.Outlined.Timer),
                RcBottomBarItem("Doom Scroll", Icons.Outlined.Pets),
                RcBottomBarItem("Stats", Icons.Outlined.BarChart),
                RcBottomBarItem("Settings", Icons.Outlined.Settings),
            ),
            selectedIndex = 0,
            onSelect = {},
        ) {
            AppListScreenContent(
                apps = sampleAppInfo,
                searchQuery = "",
                sortOption = SortOption.USAGE,
                isLoading = false,
                onAppClick = {},
                onSearchQueryChanged = {},
                onSortOptionChanged = {},
            )
        }
    }
}
