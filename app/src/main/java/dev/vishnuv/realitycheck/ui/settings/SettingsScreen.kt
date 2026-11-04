package dev.vishnuv.realitycheck.ui.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.vishnuv.realitycheck.BuildConfig
import dev.vishnuv.realitycheck.data.ThemeMode

// Settings: the stateless layout with the real account section in its slot. The caller builds the permission rows.
@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    permissions: List<PermissionRow>,
    onBack: () -> Unit,
) {
    val (hidden, clearHidden) = hiddenCreatorsState()
    SettingsContent(
        themeMode = themeMode,
        onThemeMode = onThemeMode,
        permissions = permissions,
        account = { AccountSection() },
        version = BuildConfig.VERSION_NAME,
        onBack = onBack,
        modifier = Modifier.fillMaxSize(),
        hiddenCreators = hidden,
        onClearHidden = clearHidden,
    )
}
