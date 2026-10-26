package dev.vishnuv.realitycheck

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldLayout
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldState
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldValue
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.material3.adaptive.navigationsuite.rememberNavigationSuiteScaffoldState
import androidx.compose.runtime.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dagger.hilt.android.AndroidEntryPoint
import dev.vishnuv.realitycheck.data.repository.ThemeRepository
import dev.vishnuv.realitycheck.data.repository.applySystemNightMode
import dev.vishnuv.realitycheck.data.repository.isDark
import dev.vishnuv.realitycheck.onboarding.OnboardingRepository
import dev.vishnuv.realitycheck.onboarding.guide.PermissionGuide
import dev.vishnuv.realitycheck.onboarding.requestReview
import dev.vishnuv.realitycheck.onboarding.shouldShowOnboarding
import dev.vishnuv.realitycheck.onboarding.ui.OnboardingScreen
import dev.vishnuv.realitycheck.doomscroll.ui.DoomScrollScreen
import dev.vishnuv.realitycheck.settings.ui.SettingsScreen
import dev.vishnuv.realitycheck.stats.ui.StatsScreen
import dev.vishnuv.realitycheck.service.UsageTrackerService
import dev.vishnuv.realitycheck.ui.navigation.Screen
import dev.vishnuv.realitycheck.ui.screens.applist.AppListScreen
import dev.vishnuv.realitycheck.ui.screens.config.ConfigScreen
import dev.vishnuv.realitycheck.ui.components.RcBottomBar
import dev.vishnuv.realitycheck.ui.components.RcBottomBarItem
import dev.vishnuv.realitycheck.ui.components.RcDialog
import dev.vishnuv.realitycheck.ui.components.RcListRow
import dev.vishnuv.realitycheck.ui.components.RcNavigationRail
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.util.PermissionUtils
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var onboardingRepository: OnboardingRepository

    @Inject
    lateinit var themeRepository: ThemeRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // The window background covers the few ms until the saved choice loads, instead of a wrong-theme frame
            val themeMode = themeRepository.mode.collectAsState(initial = null).value ?: return@setContent
            val darkTheme = themeMode.isDark()
            LaunchedEffect(themeMode) { applySystemNightMode(this@MainActivity, themeMode) }
            LaunchedEffect(darkTheme) {
                // The default styles read the system setting, which an in-app choice can contradict
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(LightNavScrim, DarkNavScrim) { darkTheme },
                )
            }
            DoomPetTheme(darkTheme = darkTheme) {
                var missingPermissions by remember { mutableStateOf<List<String>>(emptyList()) }
                
                val notificationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                    onResult = { _ ->
                        checkPermissions { missingPermissions = it }
                    }
                )

                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                    // Whatever brought us back, a floating step guide has no job over our own screen,
                    // and a stale pending guide must not pull the app forward when Accessibility is enabled later
                    PermissionGuide.dismiss()
                    checkPermissions { missingPermissions = it }
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    // Nothing to draw until we know whether this is a first run
                    val status = onboardingRepository.status.collectAsState(initial = null).value ?: return@Surface
                    val completed = status.completed
                    // Decided once per launch so finishing onboarding doesn't swap the graph under the user
                    val startRoute = remember {
                        val show = shouldShowOnboarding(
                            completed,
                            status.started,
                            PermissionUtils.hasUsageStatsPermission(this@MainActivity),
                            PermissionUtils.hasOverlayPermission(this@MainActivity),
                        )
                        if (show) Screen.Onboarding.route else Screen.DoomScroll.route
                    }
                    LaunchedEffect(Unit) {
                        if (!completed && startRoute == Screen.DoomScroll.route) onboardingRepository.markCompleted()
                    }
                    val navController = rememberNavController()
                    val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route
                    val tabs = listOf(
                        Triple(Screen.AppList, R.string.tab_app_limits, Icons.Outlined.Timer),
                        Triple(Screen.DoomScroll, R.string.tab_doom_scroll, Icons.Outlined.Pets),
                        Triple(Screen.Stats, R.string.tab_stats, Icons.Outlined.BarChart),
                        Triple(Screen.Settings, R.string.tab_settings, Icons.Outlined.Settings),
                    )
                    // currentRoute is null until the NavHost's first frame, so fall back to where it will start
                    val selectedTab = tabs.indexOfFirst { it.first.route == (currentRoute ?: startRoute) }
                    // Only the top-level tabs show the bar or rail; Config and the editor stay full screen
                    val isNavBarVisible = selectedTab >= 0
                    val navSuiteState = rememberNavigationSuiteScaffoldState(
                        if (isNavBarVisible) NavigationSuiteScaffoldValue.Visible else NavigationSuiteScaffoldValue.Hidden
                    )
                    LaunchedEffect(isNavBarVisible) {
                        if (isNavBarVisible) navSuiteState.show() else navSuiteState.hide()
                    }
                    AppNavigationSuite(
                        items = tabs.map { (_, label, icon) -> RcBottomBarItem(stringResource(label), icon) },
                        selectedIndex = selectedTab,
                        onSelect = { index ->
                            navController.navigate(tabs[index].first.route) {
                                // Not findStartDestination(): after onboarding the graph's start is the popped onboarding route
                                popUpTo(Screen.DoomScroll.route) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        state = navSuiteState,
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = startRoute,
                        ) {
                            composable(Screen.Onboarding.route) {
                                OnboardingScreen(
                                    onFinished = {
                                        // Collected during the Permissions step; skipped "Recommended" battery shouldn't nag on arrival
                                        missingPermissions = emptyList()
                                        navController.navigate(Screen.DoomScroll.route) {
                                            popUpTo(Screen.Onboarding.route) { inclusive = true }
                                        }
                                    },
                                    onExit = { finish() },
                                    doneEffect = ::requestReview,
                                )
                            }
                            composable(Screen.AppList.route) {
                                AppListScreen(
                                    onAppClick = { packageName ->
                                        navController.navigate(Screen.Config.createRoute(packageName))
                                    }
                                )
                            }
                            composable(Screen.DoomScroll.route) {
                                DoomScrollScreen()
                            }
                            composable(Screen.Stats.route) {
                                StatsScreen()
                            }
                            composable(Screen.Settings.route) {
                                SettingsScreen()
                            }
                            composable(
                                route = Screen.Config.route,
                                arguments = listOf(navArgument("packageName") { type = NavType.StringType })
                            ) { backStackEntry ->
                                val packageName = backStackEntry.arguments?.getString("packageName") ?: ""
                                val savedStateHandle = backStackEntry.savedStateHandle
                                // Use collectAsState to observe changes in savedStateHandle
                                val overlayUri by savedStateHandle.getStateFlow<String?>("overlayUri", null).collectAsState()

                                ConfigScreen(
                                    packageName = packageName,
                                    overlayUriResult = overlayUri,
                                    onClearOverlayResult = { savedStateHandle.remove<String>("overlayUri") },
                                    onEditOverlay = { currentUri ->
                                        navController.navigate(Screen.OverlayEditor.createRoute(packageName, currentUri))
                                    },
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(
                                route = Screen.OverlayEditor.route,
                                arguments = listOf(
                                    navArgument("packageName") { type = NavType.StringType },
                                    navArgument("imageUri") { 
                                        type = NavType.StringType
                                        nullable = true 
                                    }
                                )
                            ) { backStackEntry ->
                                val imageUri = backStackEntry.arguments?.getString("imageUri")
                                dev.vishnuv.realitycheck.ui.screens.config.editor.OverlayEditorScreen(
                                    initialImageUri = imageUri?.let { android.net.Uri.decode(it) },
                                    onBack = { navController.popBackStack() },
                                    onSave = { newUri ->
                                        navController.previousBackStackEntry?.savedStateHandle?.set("overlayUri", newUri)
                                        navController.popBackStack()
                                    }
                                )
                            }
                        }
                    }

                    // Onboarding asks for these itself, with explanations
                    // currentRoute is null until the NavHost's first frame, so fall back to where it will start
                    if (missingPermissions.isNotEmpty() && (currentRoute ?: startRoute) != Screen.Onboarding.route) {
                        PermissionDialog(
                            missingPermissions = missingPermissions,
                            onDismiss = { missingPermissions = emptyList() },
                            onGrant = {
                                when {
                                    !PermissionUtils.hasUsageStatsPermission(this@MainActivity) -> {
                                        PermissionUtils.launchUsageStatsSettings(this@MainActivity)
                                    }
                                    !PermissionUtils.hasOverlayPermission(this@MainActivity) -> {
                                        PermissionUtils.launchOverlaySettings(this@MainActivity)
                                    }
                                    !PermissionUtils.hasNotificationPermission(this@MainActivity) -> {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    }
                                    !PermissionUtils.isIgnoringBatteryOptimizations(this@MainActivity) -> {
                                        PermissionUtils.launchBatteryOptimizationSettings(this@MainActivity)
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    private fun checkPermissions(onResult: (List<String>) -> Unit) {
        val missing = mutableListOf<String>()
        if (!PermissionUtils.hasUsageStatsPermission(this)) missing.add("Usage Access")
        if (!PermissionUtils.hasOverlayPermission(this)) missing.add("Overlay")
        if (!PermissionUtils.hasNotificationPermission(this)) missing.add("Notifications")
        val coreMissing = missing.isNotEmpty()
        if (!PermissionUtils.isIgnoringBatteryOptimizations(this)) missing.add("Unrestricted battery usage")

        Log.d("DoomPet", "Missing permissions: $missing")
        onResult(missing)

        // Battery exemption keeps the service alive but tracking works without it
        if (!coreMissing) {
            UsageTrackerService.start(this)
        }
    }
}

// enableEdgeToEdge()'s own scrims for 3-button navigation, which it keeps private
private val LightNavScrim = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val DarkNavScrim = Color.argb(0x80, 0x1b, 0x1b, 0x1b)

@Composable
fun PermissionDialog(missingPermissions: List<String>, onDismiss: () -> Unit, onGrant: () -> Unit) {
    RcDialog(
        title = "Permissions needed",
        onDismissRequest = onDismiss,
        confirmText = "Grant",
        onConfirm = onGrant,
        dismissText = "Later",
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            missingPermissions.forEach { permission ->
                RcListRow(title = permission, trailing = null)
            }
        }
    }
}

/** Bottom bar on phones, rail along the start edge on wider windows. */
@Composable
internal fun AppNavigationSuite(
    items: List<RcBottomBarItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    state: NavigationSuiteScaffoldState = rememberNavigationSuiteScaffoldState(),
    content: @Composable () -> Unit,
) {
    val type = NavigationSuiteScaffoldDefaults.navigationSuiteType(currentWindowAdaptiveInfo())
    NavigationSuiteScaffoldLayout(
        navigationSuite = {
            if (type.isBar()) {
                RcBottomBar(items = items, selectedIndex = selectedIndex, onSelect = onSelect)
            } else {
                RcNavigationRail(items = items, selectedIndex = selectedIndex, onSelect = onSelect)
            }
        },
        navigationSuiteType = type,
        state = state,
        content = content,
    )
}

private fun NavigationSuiteType.isBar() = this == NavigationSuiteType.NavigationBar ||
    this == NavigationSuiteType.ShortNavigationBarCompact ||
    this == NavigationSuiteType.ShortNavigationBarMedium
