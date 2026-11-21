package dev.vishnuv.realitycheck.ui.onboarding.guide

import android.app.AppOpsManager
import dev.vishnuv.realitycheck.ui.components.rcPressScale
import dev.vishnuv.realitycheck.ui.components.rememberRcPress
import android.app.PictureInPictureParams
import android.content.ActivityNotFoundException
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.data.SettingsRepository
import dev.vishnuv.realitycheck.ui.components.RcCard
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.rcButton
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import dev.vishnuv.realitycheck.ui.theme.isDark
import dev.vishnuv.realitycheck.util.PermissionUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference
import javax.inject.Inject

/**
 * Translucent card with a mock Settings screen acting out the steps. "Got it" opens the Settings screen and shrinks
 * this into a picture-in-picture window that keeps playing them while the user works in Settings.
 */
// The manifest's android:configChanges includes uiMode|locale|layoutDirection besides the PiP ones, so a theme or
// language change in PiP doesn't recreate it, and excludeFromRecents keeps it out of Recents as its own task.
@AndroidEntryPoint
class PermissionGuideActivity : ComponentActivity() {

    @Inject
    lateinit var settings: SettingsRepository

    private var inPip by mutableStateOf(false)
    private var opWatcher: AppOpsManager.OnOpChangedListener? = null
    private var returned = false
    private var kind: GuideKind? = null
    private var leavingForSettings = false
    private var showCard = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val kind = intent.getStringExtra(EXTRA_KIND)?.let { name -> GuideKind.entries.firstOrNull { it.name == name } }
        this.kind = kind
        if (kind == null) {
            finish()
            return
        }
        showCard = intent.getBooleanExtra(EXTRA_SHOW_CARD, true)
        // Direct mode shows nothing before Settings opens, so there is nothing to dim behind
        if (!showCard) window.setDimAmount(0f)
        // Recreated while already in PiP: the exit check in onPictureInPictureModeChanged needs to know
        inPip = isInPictureInPictureMode
        leavingForSettings = savedInstanceState?.getBoolean(STATE_LEFT) ?: false
        current = WeakReference(this)
        val steps = guideSteps(kind, brandOf(Build.MANUFACTURER))
        // Same layout on every API level: the card already pads itself above the navigation bar
        enableEdgeToEdge()
        setContent {
            val themeMode = settings.themeMode.collectAsState(initial = null).value ?: return@setContent
            DoomPetTheme(darkTheme = themeMode.isDark()) {
                if (inPip) {
                    GuideAnimation(steps, Modifier.fillMaxSize(), showCaption = true)
                } else if (showCard) {
                    GuideCard(guideTitle(kind), steps, onGotIt = ::onGotIt)
                }
                // Direct mode draws nothing: onResume opens Settings at once
            }
        }
        // Accessibility has a service callback (PermissionGuide.onAccessibilityConnected); these two do not
        if (kind == GuideKind.USAGE) watchForGrant(kind)
    }

    // Direct mode: the first resume is the "Got it". A later resume outside PiP (restored after process death, or
    // the PiP window expanded) would be a blank full-screen window that eats touches, so it finishes
    override fun onResume() {
        super.onResume()
        if (showCard) return
        if (directModeShouldFinish(leavingForSettings, isInPictureInPictureMode)) finish()
        else if (!leavingForSettings) onGotIt()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_LEFT, leavingForSettings)
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        // Leaving PiP (Settings closed, or the window was expanded) would otherwise drop the full card over our own app
        if (inPip && !isInPictureInPictureMode) finish()
        inPip = isInPictureInPictureMode
    }

    override fun onDestroy() {
        opWatcher?.let { getSystemService(AppOpsManager::class.java).stopWatchingMode(it) }
        if (current?.get() === this) current = null
        // Closed without the permission granted (Back on the card, the PiP window closed): nothing is pending any
        // more. A recreation is not a close, and a grant clears it through PermissionGuide.dismiss()
        if (isFinishing && !returned && PermissionGuide.pending == kind) PermissionGuide.pending = null
        super.onDestroy()
    }

    private fun onGotIt() {
        val kind = kind ?: return
        leavingForSettings = true
        try {
            PermissionGuide.launchSettings(this, kind)
        } catch (e: ActivityNotFoundException) {
            // No Settings screen to open on this phone: nothing for the guide to float over
            leavingForSettings = false
            finish()
        } catch (e: SecurityException) {
            // Some OEM Settings screens refuse to be started by other apps
            leavingForSettings = false
            finish()
        }
    }

    // Entering PiP as Settings takes over (rather than before) means our own screen never resumes in between
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!leavingForSettings || inPip) return
        // Some OEMs disable PiP or let the user turn it off per app; Settings is still on screen without it
        val entered = runCatching {
            enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(DESIGN_WIDTH.value.toInt(), DESIGN_HEIGHT.value.toInt())).build())
        }.getOrDefault(false)
        if (!entered) finish()
    }

    private fun watchForGrant(kind: GuideKind) {
        val op = AppOpsManager.OPSTR_GET_USAGE_STATS
        val listener = AppOpsManager.OnOpChangedListener { _, pkg -> if (pkg == packageName) runOnUiThread { checkGranted(kind) } }
        getSystemService(AppOpsManager::class.java).startWatchingMode(op, packageName, listener)
        opWatcher = listener
        // The op callback is unreliable on some versions
        lifecycleScope.launch {
            while (isActive) {
                delay(500)
                checkGranted(kind)
            }
        }
    }

    private fun checkGranted(kind: GuideKind) {
        val granted = when (kind) {
            GuideKind.USAGE -> PermissionUtils.hasUsageStatsPermission(this)
            GuideKind.ACCESSIBILITY, GuideKind.RESTART -> false
        }
        if (granted && !returned) {
            returned = true
            PermissionGuide.returnToApp(this)
        }
    }

    companion object {
        const val EXTRA_KIND = "kind"
        const val EXTRA_SHOW_CARD = "show_card"
        private const val STATE_LEFT = "left_for_settings"
        private var current: WeakReference<PermissionGuideActivity>? = null

        fun finishCurrent() {
            current?.get()?.finish()
            current = null
        }
    }
}

@Composable
private fun GuideCard(titleRes: Int, steps: List<GuideStep>, onGotIt: () -> Unit) {
    val c = RcTheme.colors
    var current by rememberSaveable { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        RcCard(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(16.dp),
        ) {
            Text(stringResource(titleRes), style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
            Spacer(Modifier.height(14.dp))
            GuideAnimation(steps, Modifier.fillMaxWidth().height(DESIGN_HEIGHT), onStep = { current = it })
            Spacer(Modifier.height(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                steps.forEachIndexed { index, step ->
                    val active = index == current
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(if (active) c.selected else c.border))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            stringResource(step.text),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (active) c.textPrimary else c.textSecondary,
                        )
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            val gotIt = stringResource(R.string.guide_got_it)
            val press = rememberRcPress()
            Row(
                Modifier
                    .rcPressScale(press)
                    .fillMaxWidth()
                    .height(RcDimens.ButtonHeight)
                    .clip(RoundedCornerShape(RcDimens.ButtonRadius))
                    .background(c.accent)
                    .rcButton(gotIt, press = press, onClick = onGotIt),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(gotIt, style = MaterialTheme.typography.labelLarge, color = c.onAccent, maxLines = 1)
            }
        }
    }
}
