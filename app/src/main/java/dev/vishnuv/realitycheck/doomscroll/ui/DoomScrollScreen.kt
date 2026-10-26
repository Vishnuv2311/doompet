package dev.vishnuv.realitycheck.doomscroll.ui

import android.content.res.Configuration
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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.doomscroll.Animal
import dev.vishnuv.realitycheck.doomscroll.AnimalHealth
import dev.vishnuv.realitycheck.doomscroll.AnimalState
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
import dev.vishnuv.realitycheck.ui.components.rcContentWidth
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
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
    DoomScrollContent(
        state = state,
        onTurnOn = { PermissionUtils.launchAccessibilitySettings(context) },
        onEnabledChange = viewModel::setEnabled,
        onAnimalPick = viewModel::setAnimal,
        onLimitChange = viewModel::setLimit,
        onAppToggle = viewModel::setAppEnabled,
    )
}

@Composable
private fun DoomScrollContent(
    state: DoomScrollUiState,
    onTurnOn: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onAnimalPick: (Animal) -> Unit,
    onLimitChange: (Int) -> Unit,
    onAppToggle: (String, Boolean) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RcTheme.colors.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .rcContentWidth()
            .padding(top = 24.dp, bottom = RcDimens.SectionGap),
    ) {
        RcLargeTitle(stringResource(R.string.doom_scroll_title))
        Spacer(Modifier.height(20.dp))
        Column(
            modifier = Modifier.padding(horizontal = RcDimens.ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(RcDimens.ItemGap),
        ) {
            if (!state.serviceEnabled) {
                DisclosureCard(onTurnOn = onTurnOn)
            }
            TodayCard(state)
            CountingCard(state.settings.enabled, state.settings.dailyLimit, onEnabledChange, onLimitChange)
        }
        Spacer(Modifier.height(RcDimens.SectionGap))
        AnimalPicker(state.settings.animal, onAnimalPick)
        Spacer(Modifier.height(RcDimens.SectionGap))
        AppToggles(state.settings.enabledApps, onAppToggle)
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
                if (state.animalState.dead) {
                    Text(
                        stringResource(R.string.doom_scroll_dead, state.settings.animal.displayName),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.danger,
                    )
                }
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

// The Count reels switch and the daily limit it applies, in one card
@Composable
private fun CountingCard(enabled: Boolean, limit: Int, onEnabledChange: (Boolean) -> Unit, onLimitChange: (Int) -> Unit) {
    // Local value while dragging; DataStore is written once the thumb is released
    var dragging by remember(limit) { mutableFloatStateOf(limit.toFloat()) }
    RcCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
        SettingRow(stringResource(R.string.doom_scroll_enabled), enabled, onEnabledChange)
        Column(Modifier.padding(start = 14.dp, top = 8.dp, end = 14.dp, bottom = 12.dp)) {
            Text(
                stringResource(R.string.doom_scroll_limit, dragging.roundToInt()),
                style = MaterialTheme.typography.titleSmall,
                color = RcTheme.colors.textPrimary,
            )
            LimitSlider(dragging, onValueChange = { dragging = it }, onFinished = { onLimitChange(dragging.roundToInt()) })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LimitSlider(value: Float, onValueChange: (Float) -> Unit, onFinished: () -> Unit) {
    val c = RcTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val label = stringResource(R.string.doom_scroll_limit_label)
    Slider(
        modifier = Modifier.semantics {
            contentDescription = label
            stateDescription = value.roundToInt().toString()
        },
        value = value,
        onValueChange = onValueChange,
        onValueChangeFinished = onFinished,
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

@Composable
internal fun DoomScrollPreview(state: DoomScrollUiState) {
    DoomPetTheme {
        DoomScrollContent(
            state = state,
            onTurnOn = {},
            onEnabledChange = {},
            onAnimalPick = {},
            onLimitChange = {},
            onAppToggle = { _, _ -> },
        )
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DoomScrollScreenPreview() {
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

@Preview(showBackground = true)
@Composable
private fun DoomScrollServiceOffPreview() {
    DoomScrollPreview(DoomScrollUiState(serviceEnabled = false))
}

@Preview(showBackground = true)
@Composable
private fun DoomScrollDeadPreview() {
    DoomScrollPreview(
        DoomScrollUiState(
            serviceEnabled = true,
            todayTotal = 34,
            todayDamage = AnimalHealth.DEFAULT_LIMIT,
            perApp = mapOf("com.instagram.android" to 34),
            animalState = AnimalState(stage = 4, dead = true),
        )
    )
}
