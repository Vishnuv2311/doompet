package dev.vishnuv.realitycheck.ui.onboarding.guide

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import dev.vishnuv.realitycheck.stats.StatEvent
import dev.vishnuv.realitycheck.stats.Stats
import dev.vishnuv.realitycheck.ui.MainActivity
import dev.vishnuv.realitycheck.util.PermissionUtils

/**
 * Shows [PermissionGuideActivity] for a permission; it opens the Settings screen itself and floats over it, and the
 * user is brought back once the permission is granted. Process-wide state: the guide, the accessibility service and
 * MainActivity share a process.
 */
object PermissionGuide {

    @Volatile
    var pending: GuideKind? = null
        internal set

    /**
     * [showCard] false is direct mode: no card, the guide opens Settings at once and shrinks into the picture-in-picture
     * window. The caller has already shown its own explanation (the Accessibility disclosure, a permission rationale).
     */
    fun open(activity: Activity, kind: GuideKind, showCard: Boolean = true) {
        pending = kind
        // Empty taskAffinity keeps it out of our main task, so it can float over Settings in its own PiP task
        activity.startActivity(
            Intent(activity, PermissionGuideActivity::class.java)
                .putExtra(PermissionGuideActivity.EXTRA_KIND, kind.name)
                .putExtra(PermissionGuideActivity.EXTRA_SHOW_CARD, showCard)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    // Launched from the guide, not before it: some Settings screens go through a trampoline that would land on top of the guide
    internal fun launchSettings(activity: Activity, kind: GuideKind) {
        // CLEAR_TASK so pages from earlier permissions don't stack up behind this one
        val clear = Intent.FLAG_ACTIVITY_CLEAR_TASK
        when (kind) {
            GuideKind.USAGE -> PermissionUtils.launchUsageStatsSettings(activity, clear)
            GuideKind.ACCESSIBILITY -> {
                // The step most people leave at: how many get as far as Android's page
                Stats.log(StatEvent.AccessSettingsOpened)
                PermissionUtils.launchAccessibilitySettings(activity, clear)
            }
            GuideKind.RESTART -> PermissionUtils.launchAccessibilitySettings(activity, clear)
        }
    }

    fun onAccessibilityConnected(context: Context) {
        val kind = pending
        if (shouldReturnOnAccessibilityConnect(kind)) returnToApp(context, keepRunning = keepRunningAfter(kind, brandOf(Build.MANUFACTURER)))
    }

    // Accessibility services and visible (PiP) activities are both allowed to start activities from the background.
    // keepRunning: land on the Keep running steps instead of where the app was.
    fun returnToApp(context: Context, keepRunning: Boolean = false) {
        context.startActivity(
            Intent(context, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            ).apply { if (keepRunning) putExtra(MainActivity.EXTRA_OPEN_KEEP_RUNNING, true) }
        )
        dismiss()
    }

    fun dismiss() {
        pending = null
        PermissionGuideActivity.finishCurrent()
    }
}
