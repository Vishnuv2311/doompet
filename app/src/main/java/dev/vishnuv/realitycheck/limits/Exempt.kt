package dev.vishnuv.realitycheck.limits

import android.content.Context
import android.content.Intent
import android.telecom.TelecomManager

/**
 * Apps that can never be limited or blocked, so no limit can lock the user out: DoomPet, Settings,
 * System UI, every home launcher and the default dialer. Home launchers and the dialer are found
 * through PackageManager, so on API 30+ they need `<queries>` for the HOME intent to be seen.
 */
fun exemptPackages(context: Context): Set<String> {
    val exempt = mutableSetOf(context.packageName, "com.android.settings", "com.android.systemui")
    val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    queryActivities(context.packageManager, home).mapTo(exempt) { it.activityInfo.packageName }
    val dialer = try {
        (context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager)?.defaultDialerPackage
    } catch (_: SecurityException) {
        null
    }
    if (dialer != null) exempt += dialer
    return exempt
}
