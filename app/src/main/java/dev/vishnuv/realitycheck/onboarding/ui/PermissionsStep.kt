package dev.vishnuv.realitycheck.onboarding.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.onboarding.NotificationAction
import dev.vishnuv.realitycheck.onboarding.OnboardingPermission
import dev.vishnuv.realitycheck.onboarding.OnboardingUiState
import dev.vishnuv.realitycheck.onboarding.guide.GuideKind
import dev.vishnuv.realitycheck.onboarding.guide.PermissionGuide
import dev.vishnuv.realitycheck.onboarding.needsAccessibilityConfirm
import dev.vishnuv.realitycheck.ui.components.RcCheckBadge
import dev.vishnuv.realitycheck.ui.components.RcDialog
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcListRow
import dev.vishnuv.realitycheck.ui.components.RcPill
import dev.vishnuv.realitycheck.ui.components.RcPrimaryButton
import dev.vishnuv.realitycheck.ui.components.RcSecondaryButton
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import dev.vishnuv.realitycheck.util.PermissionUtils

private val OnboardingPermission.titleRes
    get() = when (this) {
        OnboardingPermission.USAGE -> R.string.onboarding_perm_usage
        OnboardingPermission.OVERLAY -> R.string.onboarding_perm_overlay
        OnboardingPermission.NOTIFICATIONS -> R.string.onboarding_perm_notifications
        OnboardingPermission.ACCESSIBILITY -> R.string.onboarding_perm_accessibility
        OnboardingPermission.BATTERY -> R.string.onboarding_perm_battery
    }

private val OnboardingPermission.whyRes
    get() = when (this) {
        OnboardingPermission.USAGE -> R.string.onboarding_perm_usage_why
        OnboardingPermission.OVERLAY -> R.string.onboarding_perm_overlay_why
        OnboardingPermission.NOTIFICATIONS -> R.string.onboarding_perm_notifications_why
        OnboardingPermission.ACCESSIBILITY -> R.string.onboarding_perm_accessibility_why
        OnboardingPermission.BATTERY -> R.string.onboarding_perm_battery_why
    }

// Below Android 13 notifications need no runtime grant, so the row would only ever show a tick
private val shownPermissions = OnboardingPermission.entries.filter {
    it != OnboardingPermission.NOTIFICATIONS || Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
}

private fun currentPermissions(context: Context): Map<OnboardingPermission, Boolean> = mapOf(
    OnboardingPermission.USAGE to PermissionUtils.hasUsageStatsPermission(context),
    OnboardingPermission.OVERLAY to PermissionUtils.hasOverlayPermission(context),
    OnboardingPermission.NOTIFICATIONS to PermissionUtils.hasNotificationPermission(context),
    OnboardingPermission.ACCESSIBILITY to PermissionUtils.isReelServiceEnabled(context),
    OnboardingPermission.BATTERY to PermissionUtils.isIgnoringBatteryOptimizations(context),
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PermissionsStep(
    state: OnboardingUiState,
    stepLabel: String,
    onRefresh: (Map<OnboardingPermission, Boolean>) -> Unit,
    allowNotifications: () -> NotificationAction,
    onNotificationResult: (Boolean) -> Unit,
    onContinue: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context.findActivity()
    var showDisclosure by rememberSaveable { mutableStateOf(false) }
    var showSkipConfirm by rememberSaveable { mutableStateOf(false) }
    var showWhy by rememberSaveable { mutableStateOf(false) }

    // MainActivity dismisses any floating guide on resume; this only refreshes the ticks
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        onRefresh(currentPermissions(context))
    }

    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        onNotificationResult(granted)
        onRefresh(currentPermissions(context))
    }

    fun allow(permission: OnboardingPermission) {
        when (permission) {
            OnboardingPermission.USAGE -> activity?.let { PermissionGuide.open(it, GuideKind.USAGE) }
            OnboardingPermission.OVERLAY -> activity?.let { PermissionGuide.open(it, GuideKind.OVERLAY) }
            OnboardingPermission.NOTIFICATIONS -> when (allowNotifications()) {
                NotificationAction.Request -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }
                NotificationAction.OpenSettings -> context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                )
            }
            OnboardingPermission.ACCESSIBILITY -> showDisclosure = true
            OnboardingPermission.BATTERY -> PermissionUtils.launchBatteryOptimizationSettings(context)
        }
    }

    OnboardingPage(
        title = stringResource(R.string.onboarding_permissions_title),
        buttonText = stringResource(R.string.onboarding_continue),
        onButton = { if (needsAccessibilityConfirm(state.granted)) showSkipConfirm = true else onContinue() },
        buttonEnabled = state.canContinue,
        stepLabel = stepLabel,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = RcDimens.ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            shownPermissions.forEach { permission ->
                val granted = state.granted[permission] == true
                RcListRow(
                    title = stringResource(permission.titleRes),
                    subtitle = stringResource(permission.whyRes),
                    trailing = {
                        if (granted) {
                            RcCheckBadge()
                        } else {
                            if (permission == OnboardingPermission.BATTERY) {
                                RcPill(stringResource(R.string.onboarding_recommended))
                                Spacer(Modifier.width(8.dp))
                            }
                            AllowChip { allow(permission) }
                        }
                    },
                    onClick = if (granted) null else ({ allow(permission) }),
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.onboarding_why_link),
                style = MaterialTheme.typography.bodyMedium,
                color = RcTheme.colors.textSecondary,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { showWhy = true }
                    .padding(vertical = 8.dp),
            )
        }
    }

    if (showDisclosure) {
        ModalBottomSheet(onDismissRequest = { showDisclosure = false }, containerColor = RcTheme.colors.background) {
            SheetBody {
                Text(stringResource(R.string.onboarding_disclosure_title), style = MaterialTheme.typography.titleLarge, color = RcTheme.colors.textPrimary)
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.doom_scroll_disclosure), style = MaterialTheme.typography.bodyMedium, color = RcTheme.colors.textPrimary)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.onboarding_disclosure_never), style = MaterialTheme.typography.bodyMedium, color = RcTheme.colors.textSecondary)
                Spacer(Modifier.height(20.dp))
                RcPrimaryButton(
                    stringResource(R.string.doom_scroll_turn_on),
                    {
                        showDisclosure = false
                        activity?.let { PermissionGuide.open(it, GuideKind.ACCESSIBILITY) }
                    },
                    Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                RcSecondaryButton(stringResource(R.string.onboarding_not_now), { showDisclosure = false }, Modifier.fillMaxWidth())
            }
        }
    }

    if (showWhy) {
        ModalBottomSheet(onDismissRequest = { showWhy = false }, containerColor = RcTheme.colors.background) {
            SheetBody {
                Text(stringResource(R.string.onboarding_why_link), style = MaterialTheme.typography.titleLarge, color = RcTheme.colors.textPrimary)
                Spacer(Modifier.height(12.dp))
                shownPermissions.forEach { permission ->
                    Text(
                        "${stringResource(permission.titleRes)}: ${stringResource(permission.whyRes)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RcTheme.colors.textPrimary,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
            }
        }
    }

    if (showSkipConfirm) {
        RcDialog(
            title = stringResource(R.string.onboarding_perm_accessibility),
            onDismissRequest = { showSkipConfirm = false },
            confirmText = stringResource(R.string.onboarding_skip_a11y_continue),
            onConfirm = {
                showSkipConfirm = false
                onContinue()
            },
            dismissText = stringResource(R.string.onboarding_skip_a11y_turn_on),
            onDismiss = {
                showSkipConfirm = false
                showDisclosure = true
            },
        ) {
            Text(stringResource(R.string.onboarding_skip_a11y_body), style = MaterialTheme.typography.bodyMedium, color = RcTheme.colors.textSecondary)
        }
    }
}

@Composable
private fun SheetBody(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = RcDimens.ScreenPadding)
            .padding(bottom = 16.dp)
    ) { content() }
}

@Composable
private fun AllowChip(onClick: () -> Unit) {
    val c = RcTheme.colors
    Text(
        stringResource(R.string.onboarding_allow),
        style = MaterialTheme.typography.labelLarge,
        color = c.onInk,
        modifier = Modifier
            .clip(CircleShape)
            .background(c.ink)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}
