package dev.vishnuv.realitycheck.onboarding.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.doomscroll.Animal
import dev.vishnuv.realitycheck.doomscroll.AnimalState
import dev.vishnuv.realitycheck.doomscroll.detect.Detectors
import dev.vishnuv.realitycheck.doomscroll.service.AnimalOverlayContent
import dev.vishnuv.realitycheck.doomscroll.ui.APP_NAMES
import dev.vishnuv.realitycheck.doomscroll.ui.AnimalPicker
import dev.vishnuv.realitycheck.onboarding.LIMIT_PRESETS
import dev.vishnuv.realitycheck.onboarding.OnboardingUiState
import dev.vishnuv.realitycheck.onboarding.parseCustomLimit
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcIconCircle
import dev.vishnuv.realitycheck.ui.components.RcLargeTitle
import dev.vishnuv.realitycheck.ui.components.RcListRow
import dev.vishnuv.realitycheck.ui.components.RcPill
import dev.vishnuv.realitycheck.ui.components.RcPrimaryButton
import dev.vishnuv.realitycheck.ui.components.RcRadio
import dev.vishnuv.realitycheck.ui.components.RcSwitch
import dev.vishnuv.realitycheck.ui.components.rcContentWidth
import dev.vishnuv.realitycheck.ui.theme.RcTheme

/** Shared frame: optional "N of 3", large title, scrolling body, one button pinned to the bottom. */
@Composable
internal fun OnboardingPage(
    title: String,
    buttonText: String,
    onButton: () -> Unit,
    buttonEnabled: Boolean = true,
    stepLabel: String? = null,
    body: @Composable ColumnScope.() -> Unit,
) {
    val c = RcTheme.colors
    Column(
        Modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            // Keeps Continue above the keyboard while typing a custom limit
            .imePadding()
    ) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .rcContentWidth()
        ) {
            Spacer(Modifier.height(16.dp))
            if (stepLabel != null) {
                Text(
                    stepLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = c.textSecondary,
                    modifier = Modifier.padding(horizontal = RcDimens.ScreenPadding),
                )
                Spacer(Modifier.height(8.dp))
            }
            RcLargeTitle(title)
            Spacer(Modifier.height(RcDimens.SectionGap))
            body()
            Spacer(Modifier.height(RcDimens.SectionGap))
        }
        RcPrimaryButton(
            buttonText,
            onButton,
            Modifier
                .rcContentWidth()
                .padding(RcDimens.ScreenPadding),
            enabled = buttonEnabled,
        )
    }
}

@Composable
internal fun WelcomeStep(animal: Animal, onStart: () -> Unit) {
    val c = RcTheme.colors
    Column(
        Modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(RcDimens.ScreenPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Column(Modifier.widthIn(max = RcDimens.MaxContentWidth), horizontalAlignment = Alignment.CenterHorizontally) {
                AnimalOverlayContent(animal = animal, state = AnimalState(0, false), reaction = null, modifier = Modifier.size(180.dp))
                Spacer(Modifier.height(24.dp))
                Text(
                    stringResource(R.string.onboarding_welcome_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = c.textPrimary,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.onboarding_welcome_body),
                    style = MaterialTheme.typography.bodyLarge,
                    color = c.textSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
        RcPrimaryButton(stringResource(R.string.onboarding_get_started), onStart, Modifier.rcContentWidth())
    }
}

@Composable
internal fun AppsStep(state: OnboardingUiState, stepLabel: String, onToggle: (String) -> Unit, onContinue: () -> Unit) {
    val c = RcTheme.colors
    OnboardingPage(
        title = stringResource(R.string.onboarding_apps_title),
        buttonText = stringResource(R.string.onboarding_continue),
        onButton = onContinue,
        buttonEnabled = state.canContinue,
        stepLabel = stepLabel,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = RcDimens.ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.installedApps.isEmpty()) {
                Text(stringResource(R.string.onboarding_apps_none), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            }
            state.installedApps.forEach { pkg ->
                val checked = pkg in state.enabledApps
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
                    onClick = { onToggle(pkg) },
                )
            }
        }
    }
}

@Composable
internal fun LimitStep(
    state: OnboardingUiState,
    stepLabel: String,
    onPickLimit: (Int) -> Unit,
    onPickCustom: (String) -> Unit,
    onPickAnimal: (Animal) -> Unit,
    onContinue: () -> Unit,
) {
    val c = RcTheme.colors
    var customSelected by rememberSaveable { mutableStateOf(state.limit !in LIMIT_PRESETS) }
    var customText by rememberSaveable { mutableStateOf(if (state.limit in LIMIT_PRESETS) "" else state.limit.toString()) }
    val customValid = parseCustomLimit(customText) != null
    OnboardingPage(
        title = stringResource(R.string.onboarding_limit_title),
        buttonText = stringResource(R.string.onboarding_continue),
        onButton = onContinue,
        // An invalid custom number is never saved, so don't let the user leave thinking it was
        buttonEnabled = !customSelected || customValid,
        stepLabel = stepLabel,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = RcDimens.ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LIMIT_PRESETS.forEach { preset ->
                RcListRow(
                    title = stringResource(R.string.onboarding_limit_reels, preset),
                    trailing = { RcRadio(selected = !customSelected && state.limit == preset) },
                    onClick = {
                        customSelected = false
                        onPickLimit(preset)
                    },
                )
            }
            RcListRow(
                title = stringResource(R.string.onboarding_limit_custom),
                trailing = { RcRadio(selected = customSelected) },
                onClick = {
                    customSelected = true
                    // A preset may have been saved since the field was filled; the field is what Custom means
                    onPickCustom(customText)
                },
            )
            if (customSelected) {
                OutlinedTextField(
                    value = customText,
                    onValueChange = { text ->
                        customText = text.filter(Char::isDigit).take(3)
                        onPickCustom(customText)
                    },
                    placeholder = { Text(stringResource(R.string.onboarding_limit_custom_hint)) },
                    isError = customText.isNotEmpty() && !customValid,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text(stringResource(R.string.onboarding_limit_note), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        }
        Spacer(Modifier.height(RcDimens.SectionGap))
        AnimalPicker(state.animal, onPickAnimal)
    }
}
