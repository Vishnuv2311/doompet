package dev.vishnuv.realitycheck.ui.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vishnuv.realitycheck.data.ThemeMode
import dev.vishnuv.realitycheck.market.JoinStart
import dev.vishnuv.realitycheck.ui.market.JoinSheet
import dev.vishnuv.realitycheck.ui.market.MarketJoinViewModel
import kotlinx.coroutines.launch

// Settings: the stateless layout with the real account section in its slot. The caller builds the permission rows.
@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    permissions: List<PermissionRow>,
    onBack: () -> Unit,
    unreadReplies: Int = 0,
    onTalk: () -> Unit = {},
    onAbout: () -> Unit = {},
) {
    val (hidden, clearHidden) = hiddenCreatorsState()
    val join: MarketJoinViewModel = hiltViewModel(key = "market-join:settings")
    val handle by join.handle.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    // Not saved: after process death the sheet's model is empty, and an empty sheet must not open by itself
    var changing by remember { mutableStateOf(false) }
    SettingsContent(
        themeMode = themeMode,
        onThemeMode = onThemeMode,
        permissions = permissions,
        account = { AccountSection() },
        onBack = onBack,
        modifier = Modifier.fillMaxSize(),
        hiddenCreators = hidden,
        onClearHidden = clearHidden,
        unreadReplies = unreadReplies,
        onTalk = onTalk,
        onAbout = onAbout,
        marketHandle = handle,
        onMarketHandle = { scope.launch { if (join.begin(changing = true) == JoinStart.ASK) changing = true } },
    )
    if (changing) JoinSheet(join, onJoined = { changing = false }, onDismiss = { changing = false })
}
