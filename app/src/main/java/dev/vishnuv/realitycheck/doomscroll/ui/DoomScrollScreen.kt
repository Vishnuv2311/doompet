package dev.vishnuv.realitycheck.doomscroll.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import dev.vishnuv.realitycheck.util.PermissionUtils
import kotlin.math.roundToInt

private val APP_NAMES = mapOf(
    "com.google.android.youtube" to "YouTube Shorts",
    "com.instagram.android" to "Instagram Reels",
    "com.zhiliaoapp.musically" to "TikTok",
    "com.ss.android.ugc.trill" to "TikTok (Asia)",
    "com.snapchat.android" to "Snapchat Spotlight",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DoomScrollScreen(viewModel: DoomScrollViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshServiceEnabled(PermissionUtils.isReelServiceEnabled(context))
    }

    Scaffold(topBar = { CenterAlignedTopAppBar(title = { Text(stringResource(R.string.doom_scroll_title)) }) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!state.serviceEnabled) {
                DisclosureCard(onTurnOn = { PermissionUtils.launchAccessibilitySettings(context) })
            }
            SettingRow(stringResource(R.string.doom_scroll_enabled), state.settings.enabled, viewModel::setEnabled)
            TodayCard(state)
            AnimalPicker(state.settings.animal, viewModel::setAnimal)
            LimitSlider(state.settings.dailyLimit, viewModel::setLimit)
            AppToggles(state.settings.enabledApps, viewModel::setAppEnabled)
        }
    }
}

@Composable
private fun DisclosureCard(onTurnOn: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.doom_scroll_disclosure), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onTurnOn) { Text(stringResource(R.string.doom_scroll_turn_on)) }
        }
    }
}

@Composable
private fun TodayCard(state: DoomScrollUiState) {
    Card {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            AnimalOverlayContent(
                animal = state.settings.animal,
                state = state.animalState,
                reaction = null,
                modifier = Modifier.size(140.dp),
            )
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(stringResource(R.string.doom_scroll_today), style = MaterialTheme.typography.labelLarge)
                Text(
                    "${state.todayTotal} / ${state.settings.dailyLimit}",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    if (state.animalState.dead) stringResource(R.string.doom_scroll_dead, state.settings.animal.displayName)
                    else stringResource(R.string.doom_scroll_reels_left, (state.settings.dailyLimit - state.todayTotal).coerceAtLeast(0)),
                    style = MaterialTheme.typography.bodyMedium,
                )
                state.perApp.forEach { (pkg, count) ->
                    Text("${APP_NAMES[pkg] ?: pkg}: $count", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun AnimalPicker(selected: Animal, onPick: (Animal) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.doom_scroll_pick_animal), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Animal.entries.forEach { animal ->
                val isSelected = animal == selected
                OutlinedCard(
                    modifier = Modifier.weight(1f).clickable { onPick(animal) },
                    border = BorderStroke(
                        if (isSelected) 3.dp else 1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    ),
                ) {
                    Column(Modifier.padding(4.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        AnimalOverlayContent(animal = animal, state = AnimalState(0, false), reaction = null, modifier = Modifier.size(64.dp))
                        Text(animal.displayName, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun LimitSlider(limit: Int, onChange: (Int) -> Unit) {
    // Local value while dragging; DataStore is written once the thumb is released
    var dragging by remember(limit) { mutableFloatStateOf(limit.toFloat()) }
    Column {
        Text(stringResource(R.string.doom_scroll_limit, dragging.roundToInt()), style = MaterialTheme.typography.titleMedium)
        Slider(
            value = dragging,
            onValueChange = { dragging = it },
            onValueChangeFinished = { onChange(dragging.roundToInt()) },
            valueRange = AnimalHealth.LIMIT_RANGE.first.toFloat()..AnimalHealth.LIMIT_RANGE.last.toFloat(),
        )
    }
}

@Composable
private fun AppToggles(enabledApps: Set<String>, onToggle: (String, Boolean) -> Unit) {
    Column {
        Text(stringResource(R.string.doom_scroll_apps), style = MaterialTheme.typography.titleMedium)
        Detectors.SUPPORTED.forEach { pkg ->
            HorizontalDivider()
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(APP_NAMES[pkg] ?: pkg, Modifier.weight(1f))
                if (pkg in Detectors.EXPERIMENTAL) {
                    AssistChip(onClick = {}, label = { Text(stringResource(R.string.doom_scroll_experimental)) })
                    Spacer(Modifier.size(8.dp))
                }
                Switch(checked = pkg in enabledApps, onCheckedChange = { onToggle(pkg, it) })
            }
        }
    }
}

@Composable
private fun SettingRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
