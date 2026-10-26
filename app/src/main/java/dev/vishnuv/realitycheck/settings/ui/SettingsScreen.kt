package dev.vishnuv.realitycheck.settings.ui

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.data.repository.ThemeMode
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcIconCircle
import dev.vishnuv.realitycheck.ui.components.RcLargeTitle
import dev.vishnuv.realitycheck.ui.components.RcListRow
import dev.vishnuv.realitycheck.ui.components.RcRadio
import dev.vishnuv.realitycheck.ui.components.RcSectionLabel
import dev.vishnuv.realitycheck.ui.components.rcContentWidth
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme

@Composable
fun SettingsScreen(viewModel: SettingsViewModel = hiltViewModel()) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    SettingsContent(themeMode, viewModel::setThemeMode)
}

@Composable
internal fun SettingsContent(themeMode: ThemeMode, onThemeModeChange: (ThemeMode) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RcTheme.colors.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .rcContentWidth()
            .padding(top = 24.dp, bottom = RcDimens.SectionGap),
    ) {
        RcLargeTitle(stringResource(R.string.settings_title))
        Spacer(Modifier.height(RcDimens.SectionGap))
        RcSectionLabel(stringResource(R.string.settings_theme))
        Spacer(Modifier.height(RcDimens.ItemGap))
        Column(
            modifier = Modifier.padding(horizontal = RcDimens.ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            listOf(
                Triple(ThemeMode.SYSTEM, R.string.theme_system, Icons.Rounded.BrightnessMedium),
                Triple(ThemeMode.LIGHT, R.string.theme_light, Icons.Rounded.LightMode),
                Triple(ThemeMode.DARK, R.string.theme_dark, Icons.Rounded.DarkMode),
            ).forEach { (mode, label, icon) ->
                RcListRow(
                    title = stringResource(label),
                    leading = {
                        RcIconCircle {
                            Icon(icon, contentDescription = null, tint = RcTheme.colors.textPrimary, modifier = Modifier.size(20.dp))
                        }
                    },
                    trailing = { RcRadio(selected = themeMode == mode, modifier = Modifier.size(22.dp)) },
                    onClick = { onThemeModeChange(mode) },
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SettingsScreenPreview() {
    DoomPetTheme { SettingsContent(ThemeMode.SYSTEM, onThemeModeChange = {}) }
}
