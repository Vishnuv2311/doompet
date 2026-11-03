package dev.vishnuv.realitycheck.util

import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import dev.vishnuv.realitycheck.service.ReelService

/**
 * Whether [enabled], the value of `enabled_accessibility_services`, lists [ours] (a flattened component name).
 * Entries are split on `:` and compared ignoring case; the short form `pkg/.Class` counts as `pkg/pkg.Class`.
 */
fun serviceListed(enabled: String?, ours: String): Boolean {
    if (enabled.isNullOrEmpty()) return false
    return enabled.split(':').any { entry ->
        val slash = entry.indexOf('/')
        val full = if (slash > 0 && entry.startsWith(".", slash + 1)) entry.substring(0, slash + 1) + entry.substring(0, slash) + entry.substring(slash + 1) else entry
        full.equals(ours, ignoreCase = true)
    }
}

object PermissionUtils {

    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun hasOverlayPermission(context: Context): Boolean {
        return Settings.canDrawOverlays(context)
    }

    // Android can turn the service off after an app update, so this is checked on every resume
    fun isReelServiceEnabled(context: Context): Boolean {
        val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        return serviceListed(enabled, ComponentName(context, ReelService::class.java).flattenToString())
    }

    // extraFlags lets the guide pass CLEAR_TASK so Settings pages from earlier permissions don't stack up behind
    fun launchAccessibilitySettings(context: Context, extraFlags: Int = 0) {
        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or extraFlags })
    }

    fun launchUsageStatsSettings(context: Context, extraFlags: Int = 0) {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or extraFlags
        }
        context.startActivity(intent)
    }

    fun launchOverlaySettings(context: Context, extraFlags: Int = 0) {
        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
            data = Uri.parse("package:${context.packageName}")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or extraFlags
        }
        context.startActivity(intent)
    }
}
