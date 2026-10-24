package dev.vishnuv.realitycheck

import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Pets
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
import dev.vishnuv.realitycheck.doomscroll.ui.DoomScrollScreen
import dev.vishnuv.realitycheck.service.UsageTrackerService
import dev.vishnuv.realitycheck.ui.navigation.Screen
import dev.vishnuv.realitycheck.ui.screens.applist.AppListScreen
import dev.vishnuv.realitycheck.ui.screens.config.ConfigScreen
import dev.vishnuv.realitycheck.ui.theme.RealityCheckTheme
import dev.vishnuv.realitycheck.util.PermissionUtils

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RealityCheckTheme {
                var missingPermissions by remember { mutableStateOf<List<String>>(emptyList()) }
                
                val notificationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                    onResult = { _ ->
                        checkPermissions { missingPermissions = it }
                    }
                )

                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                    checkPermissions { missingPermissions = it }
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val navController = rememberNavController()
                    val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route
                    // Only the two top-level screens show the bar; Config and the editor stay full screen
                    val tabs = listOf(
                        Triple(Screen.AppList, R.string.tab_app_limits, Icons.Outlined.Timer),
                        Triple(Screen.DoomScroll, R.string.tab_doom_scroll, Icons.Outlined.Pets),
                    )
                    Scaffold(
                        contentWindowInsets = WindowInsets(0),
                        bottomBar = {
                            if (tabs.any { it.first.route == currentRoute }) {
                                NavigationBar {
                                    tabs.forEach { (screen, label, icon) ->
                                        NavigationBarItem(
                                            selected = currentRoute == screen.route,
                                            onClick = {
                                                navController.navigate(screen.route) {
                                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                                    launchSingleTop = true
                                                    restoreState = true
                                                }
                                            },
                                            icon = { Icon(icon, contentDescription = null) },
                                            label = { Text(stringResource(label)) },
                                        )
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        NavHost(
                            navController = navController,
                            startDestination = Screen.AppList.route,
                            modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding)
                        ) {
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

                    if (missingPermissions.isNotEmpty()) {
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

        Log.d("RealityCheck", "Missing permissions: $missing")
        onResult(missing)

        // Battery exemption keeps the service alive but tracking works without it
        if (!coreMissing) {
            UsageTrackerService.start(this)
        }
    }
}

@Composable
fun PermissionDialog(missingPermissions: List<String>, onDismiss: () -> Unit, onGrant: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Permissions Required") },
        text = { 
            Column {
                Text("RealityCheck needs the following permissions to work correctly:")
                Spacer(modifier = Modifier.height(8.dp))
                missingPermissions.forEach { permission ->
                    Text("• $permission", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(onClick = onGrant) {
                Text("Grant Next")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Later")
            }
        }
    )
}
