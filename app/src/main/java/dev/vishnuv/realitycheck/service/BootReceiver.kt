package dev.vishnuv.realitycheck.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.vishnuv.realitycheck.util.PermissionUtils

// Restarts tracking after a reboot or an app update; otherwise nothing runs until the user opens the app
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                if (PermissionUtils.hasTrackingPermissions(context)) {
                    UsageTrackerService.start(context)
                }
            }
        }
    }
}
