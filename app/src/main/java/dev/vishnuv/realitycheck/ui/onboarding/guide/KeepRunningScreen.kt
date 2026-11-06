package dev.vishnuv.realitycheck.ui.onboarding.guide

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.ui.components.LocalProblemPill
import dev.vishnuv.realitycheck.ui.components.RcCard
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcIconButton
import dev.vishnuv.realitycheck.ui.components.RcLargeTitle
import dev.vishnuv.realitycheck.ui.components.RcPrimaryButton
import dev.vishnuv.realitycheck.ui.components.RcTopBar
import dev.vishnuv.realitycheck.ui.theme.RcTheme

// The steps for this phone's maker (KeepRunning.kt), each with a button to the page it happens on
@Composable
fun KeepRunningScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val pill = LocalProblemPill.current
    val c = RcTheme.colors
    val brand = remember { brandOf(Build.MANUFACTURER) }
    val steps = remember(brand) { keepRunningSteps(brand) }
    Column(Modifier.fillMaxSize().background(c.background).safeDrawingPadding()) {
        RcTopBar(
            title = "",
            navigation = { RcIconButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back), onBack) },
        )
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth()) {
                RcLargeTitle(stringResource(R.string.keep_title), subtitle = stringResource(R.string.keep_intro))
                Spacer(Modifier.height(16.dp))
                Column(
                    Modifier.padding(horizontal = RcDimens.ScreenPadding),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    steps.forEachIndexed { i, step ->
                        RcCard(Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.keep_step_number, i + 1), style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                            Text(stringResource(step.title), style = MaterialTheme.typography.titleMedium, color = c.textPrimary, modifier = Modifier.padding(top = 2.dp))
                            Text(stringResource(step.text), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary, modifier = Modifier.padding(top = 4.dp))
                            if (step.target != KeepTarget.NONE) {
                                Spacer(Modifier.height(12.dp))
                                val didntOpen = stringResource(R.string.keep_couldnt_open)
                                val openSettings = stringResource(R.string.keep_open_settings)
                                RcPrimaryButton(stringResource(R.string.keep_open), {
                                    if (!openKeepTarget(context, brand, step.target)) {
                                        pill.show(didntOpen, openSettings) {
                                            openSystemSettings(context)
                                        }
                                    }
                                }, Modifier.fillMaxWidth())
                            }
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

/** Opens a step's page: the maker's own first, then the app's info page, then Android's settings. False when none opened. */
fun openKeepTarget(context: Context, brand: Brand, target: KeepTarget): Boolean {
    val appInfo = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    val tries = when (target) {
        KeepTarget.AUTOSTART, KeepTarget.SAMSUNG_BATTERY ->
            autostartPages(brand).map { (pkg, cls) -> Intent().setComponent(ComponentName(pkg, cls)) } + appInfo
        KeepTarget.APP_INFO -> listOf(appInfo)
        KeepTarget.NONE -> return true
    } + Intent(Settings.ACTION_SETTINGS)
    for (intent in tries) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return true
        } catch (_: ActivityNotFoundException) {
        } catch (_: SecurityException) {
            // The maker's page exists but isn't exported to other apps on this version
        }
    }
    return false
}

// The pill's Open Settings: the phone's Settings app, where the step can be found by hand
private fun openSystemSettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
    } catch (_: SecurityException) {
    }
}
