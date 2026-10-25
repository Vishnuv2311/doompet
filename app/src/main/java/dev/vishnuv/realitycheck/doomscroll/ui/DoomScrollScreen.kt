package dev.vishnuv.realitycheck.doomscroll.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.doomscroll.AnimalHealth
import dev.vishnuv.realitycheck.doomscroll.detect.Detectors
import dev.vishnuv.realitycheck.doomscroll.service.AnimalOverlayContent
import dev.vishnuv.realitycheck.ui.components.RcCard
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcIconCircle
import dev.vishnuv.realitycheck.ui.components.RcLargeTitle
import dev.vishnuv.realitycheck.ui.components.RcListRow
import dev.vishnuv.realitycheck.ui.components.RcPill
import dev.vishnuv.realitycheck.ui.components.RcPrimaryButton
import dev.vishnuv.realitycheck.ui.components.RcProgressBar
import dev.vishnuv.realitycheck.ui.components.RcSectionLabel
import dev.vishnuv.realitycheck.ui.components.RcSwitch
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import dev.vishnuv.realitycheck.util.PermissionUtils
import kotlin.math.roundToInt

@Composable
fun DoomScrollScreen(viewModel: DoomScrollViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshServiceEnabled(PermissionUtils.isReelServiceEnabled(context))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RcTheme.colors.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(top = 24.dp, bottom = RcDimens.SectionGap),
    ) {
        RcLargeTitle(stringResource(R.string.doom_scroll_title))
        Spacer(Modifier.height(20.dp))
        Column(
            modifier = Modifier.padding(horizontal = RcDimens.ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(RcDimens.ItemGap),
        ) {
            if (!state.serviceEnabled) {
                DisclosureCard(onTurnOn = { PermissionUtils.launchAccessibilitySettings(context) })
            }
            TodayCard(state)
            SettingRow(stringResource(R.string.doom_scroll_enabled), state.settings.enabled, viewModel::setEnabled)
        }
        Spacer(Modifier.height(RcDimens.SectionGap))
        AnimalPicker(state.settings.animal, viewModel::setAnimal)
        Spacer(Modifier.height(RcDimens.SectionGap))
        LimitSlider(state.settings.dailyLimit, viewModel::setLimit)
        Spacer(Modifier.height(RcDimens.SectionGap))
        AppToggles(state.settings.enabledApps, viewModel::setAppEnabled)
    }
}

@Composable
private fun DisclosureCard(onTurnOn: () -> Unit) {
    val c = RcTheme.colors
    RcCard(modifier = Modifier.fillMaxWidth()) {
        RcIconCircle {
            Icon(Icons.Outlined.Accessibility, contentDescription = null, tint = c.textPrimary, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.doom_scroll_disclosure), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
        Spacer(Modifier.height(16.dp))
        RcPrimaryButton(stringResource(R.string.doom_scroll_turn_on), onTurnOn, Modifier.fillMaxWidth())
    }
}

@Composable
private fun TodayCard(state: DoomScrollUiState) {
    val c = RcTheme.colors
    RcCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(128.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(c.cardRaised),
                contentAlignment = Alignment.Center
            ) {
                AnimalOverlayContent(
                    animal = state.settings.animal,
                    state = state.animalState,
                    reaction = null,
                    modifier = Modifier.size(120.dp),
                )
            }
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Text(stringResource(R.string.doom_scroll_today), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                Text(
                    state.todayTotal.toString(),
                    style = MaterialTheme.typography.displaySmall,
                    color = c.textPrimary,
                )
                // Health is spent by pace-weighted damage, so it can run out before the reel count reaches the limit
                Text(
                    if (state.animalState.dead) stringResource(R.string.doom_scroll_dead, state.settings.animal.displayName)
                    else stringResource(
                        R.string.doom_scroll_health_left,
                        AnimalHealth.healthLeft(state.todayDamage, state.settings.dailyLimit),
                        state.settings.dailyLimit,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.animalState.dead) c.danger else c.textPrimary,
                )
                if (state.perApp.isNotEmpty()) Spacer(Modifier.height(6.dp))
                state.perApp.forEach { (pkg, count) ->
                    Text("${APP_NAMES[pkg] ?: pkg}: $count", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        RcProgressBar(progress = (state.todayDamage.toFloat() / state.settings.dailyLimit.coerceAtLeast(1)).coerceAtMost(1f))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LimitSlider(limit: Int, onChange: (Int) -> Unit) {
    // Local value while dragging; DataStore is written once the thumb is released
    var dragging by remember(limit) { mutableFloatStateOf(limit.toFloat()) }
    val c = RcTheme.colors
    val interaction = remember { MutableInteractionSource() }
    Column(Modifier.padding(horizontal = RcDimens.ScreenPadding)) {
        RcCard(modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.doom_scroll_limit, dragging.roundToInt()), style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
            Spacer(Modifier.height(4.dp))
            val label = stringResource(R.string.doom_scroll_limit_label)
            Slider(
                modifier = Modifier.semantics {
                    contentDescription = label
                    stateDescription = dragging.roundToInt().toString()
                },
                value = dragging,
                onValueChange = { dragging = it },
                onValueChangeFinished = { onChange(dragging.roundToInt()) },
                valueRange = AnimalHealth.LIMIT_RANGE.first.toFloat()..AnimalHealth.LIMIT_RANGE.last.toFloat(),
                interactionSource = interaction,
                thumb = {
                    Box(
                        Modifier
                            .size(22.dp)
                            .shadow(2.dp, CircleShape)
                            .background(c.cardRaised, CircleShape)
                            .border(5.dp, c.ink, CircleShape)
                    )
                },
                track = { sliderState ->
                    SliderDefaults.Track(
                        sliderState = sliderState,
                        colors = SliderDefaults.colors(
                            activeTrackColor = c.ink,
                            inactiveTrackColor = c.switchTrackOff,
                        ),
                        drawStopIndicator = null,
                        thumbTrackGapSize = 0.dp,
                        modifier = Modifier.height(6.dp),
                    )
                },
            )
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.doom_scroll_damage_explainer), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        }
    }
}

@Composable
private fun AppToggles(enabledApps: Set<String>, onToggle: (String, Boolean) -> Unit) {
    val c = RcTheme.colors
    Column {
        RcSectionLabel(stringResource(R.string.doom_scroll_apps))
        Spacer(Modifier.height(RcDimens.ItemGap))
        Column(
            modifier = Modifier.padding(horizontal = RcDimens.ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Detectors.SUPPORTED.forEach { pkg ->
                val checked = pkg in enabledApps
                RcListRow(
                    title = APP_NAMES[pkg] ?: pkg,
                    leading = {
                        RcIconCircle {
                            Icon(Icons.Outlined.SmartDisplay, contentDescription = null, tint = c.textPrimary, modifier = Modifier.size(20.dp))
                        }
                    },
                    trailing = {
                        if (pkg in Detectors.EXPERIMENTAL) {
                            RcPill(stringResource(R.string.doom_scroll_experimental))
                            Spacer(Modifier.width(10.dp))
                        }
                        RcSwitch(checked = checked, onCheckedChange = null)
                    },
                    checked = checked,
                    onClick = { onToggle(pkg, !checked) },
                )
            }
        }
    }
}

@Composable
private fun SettingRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    RcListRow(
        title = label,
        leading = {
            RcIconCircle {
                Icon(Icons.Outlined.Pets, contentDescription = null, tint = RcTheme.colors.textPrimary, modifier = Modifier.size(20.dp))
            }
        },
        trailing = { RcSwitch(checked = checked, onCheckedChange = null) },
        checked = checked,
        onClick = { onChange(!checked) },
    )
}
