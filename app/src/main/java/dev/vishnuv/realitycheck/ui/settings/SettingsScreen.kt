package dev.vishnuv.realitycheck.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.vishnuv.realitycheck.data.ThemeMode
import dev.vishnuv.realitycheck.ui.OurAiCard
import dev.vishnuv.realitycheck.ui.components.RcCard
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcIconButton
import dev.vishnuv.realitycheck.ui.components.RcListRow
import dev.vishnuv.realitycheck.ui.components.RcSectionLabel
import dev.vishnuv.realitycheck.ui.components.RcTopBar
import dev.vishnuv.realitycheck.ui.components.rcContentWidth
import dev.vishnuv.realitycheck.ui.theme.RcTheme

@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    // Whether DoomPet's accessibility service is on, re-checked each time the app comes back
    trackingOn: Boolean,
    onOpenAccessibility: () -> Unit,
    onBack: () -> Unit,
) {
    Column(Modifier.safeDrawingPadding()) {
        RcTopBar(
            title = "Settings",
            navigation = { RcIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack) },
        )
        Column(
            Modifier.verticalScroll(rememberScrollState()).rcContentWidth().padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RcSectionLabel("Theme")
            RcCard(Modifier.padding(horizontal = RcDimens.ScreenPadding).fillMaxWidth(), contentPadding = PaddingValues(6.dp)) {
                ThemeSegments(themeMode, onThemeMode)
            }
            RcSectionLabel("Accessibility", Modifier.padding(top = 16.dp))
            Column(Modifier.padding(horizontal = RcDimens.ScreenPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RcListRow(
                    title = "Reel tracking",
                    subtitle = if (trackingOn) "DoomPet is counting reels in Instagram and YouTube."
                    else "Turn on DoomPet in Accessibility settings so it can count reels in Instagram and YouTube.",
                    trailing = { Text(if (trackingOn) "On" else "Off", style = MaterialTheme.typography.labelLarge, color = RcTheme.colors.textPrimary) },
                )
                RcListRow(title = "Open settings", onClick = onOpenAccessibility)
            }
            RcSectionLabel("Account", Modifier.padding(top = 16.dp))
            Column(Modifier.padding(horizontal = RcDimens.ScreenPadding)) {
                OurAiCard()
            }
        }
    }
}

// System, Light, Dark: three equal segments, the chosen one filled with ink
@Composable
private fun ThemeSegments(selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    val c = RcTheme.colors
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        ThemeMode.entries.forEach { mode ->
            val on = mode == selected
            Text(
                text = when (mode) {
                    ThemeMode.SYSTEM -> "System"
                    ThemeMode.LIGHT -> "Light"
                    ThemeMode.DARK -> "Dark"
                },
                style = MaterialTheme.typography.labelLarge,
                color = if (on) c.onInk else c.textSecondary,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (on) c.ink else c.card)
                    .selectable(selected = on, role = Role.RadioButton, onClick = { onSelect(mode) })
                    .padding(horizontal = 8.dp, vertical = 12.dp),
                textAlign = TextAlign.Center,
            )
        }
    }
}
