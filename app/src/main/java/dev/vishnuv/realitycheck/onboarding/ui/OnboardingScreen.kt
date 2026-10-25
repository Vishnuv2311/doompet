package dev.vishnuv.realitycheck.onboarding.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.doomscroll.AnimalState
import dev.vishnuv.realitycheck.doomscroll.service.AnimalOverlayContent
import dev.vishnuv.realitycheck.onboarding.OnboardingStep
import dev.vishnuv.realitycheck.onboarding.OnboardingUiState
import dev.vishnuv.realitycheck.onboarding.OnboardingViewModel
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlinx.coroutines.launch

private const val SETUP_STEPS = 3

@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    onExit: () -> Unit,
    doneEffect: suspend (Activity) -> Unit = {},
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    BackHandler { if (!viewModel.back()) onExit() }

    AnimatedContent(
        targetState = state.step,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "onboardingStep",
    ) { step ->
        val stepLabel = stringResource(R.string.onboarding_step, step.ordinal, SETUP_STEPS)
        when (step) {
            OnboardingStep.WELCOME -> WelcomeStep(state.animal, viewModel::next)
            OnboardingStep.APPS -> AppsStep(state, stepLabel, { viewModel.toggleApp(it) }, viewModel::next)
            OnboardingStep.LIMIT -> LimitStep(state, stepLabel, { viewModel.pickLimit(it) }, { viewModel.pickCustom(it) }, { viewModel.pickAnimal(it) }, viewModel::next)
            OnboardingStep.PERMISSIONS -> PermissionsStep(
                state = state,
                stepLabel = stepLabel,
                onRefresh = viewModel::refreshPermissions,
                allowNotifications = viewModel::allowNotifications,
                onNotificationResult = viewModel::onNotificationResult,
                onContinue = viewModel::next,
            )
            OnboardingStep.DONE -> DoneStep(
                state = state,
                doneEffect = doneEffect,
                // Leaving pops this screen and its ViewModel, so the flag must be written before navigating
                onGo = { scope.launch { viewModel.finish().join(); onFinished() } },
            )
        }
    }
}

@Composable
private fun DoneStep(state: OnboardingUiState, doneEffect: suspend (Activity) -> Unit, onGo: () -> Unit) {
    val c = RcTheme.colors
    val activity = LocalContext.current as? Activity
    LaunchedEffect(Unit) { activity?.let { doneEffect(it) } }
    val watching = state.installedApps.count { it in state.enabledApps }
    OnboardingPage(
        title = stringResource(R.string.onboarding_done_title),
        buttonText = stringResource(R.string.onboarding_done_cta),
        onButton = onGo,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = RcDimens.ScreenPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AnimalOverlayContent(animal = state.animal, state = AnimalState(0, false), reaction = null, modifier = Modifier.size(180.dp))
            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(
                    R.string.onboarding_done_summary,
                    pluralStringResource(R.plurals.onboarding_done_watching, watching, watching),
                    state.limit,
                    state.animal.displayName,
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = c.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}
