package dev.vishnuv.realitycheck.ui.onboarding.guide

import androidx.annotation.StringRes
import dev.vishnuv.realitycheck.R

/**
 * Keeping the reel service alive on phones that stop apps to save battery. Xiaomi, Oppo, Realme, OnePlus, vivo and
 * Samsung kill background apps, accessibility services included, which leaves DoomPet "on" in Settings but blind
 * (TrackingCheck notices only days later). The steps come from dontkillmyapp.com (checked 2026-11-06): autostart,
 * battery without restrictions, and locking the app in Recents. Pure Kotlin: the screen opens the targets.
 */
enum class KeepTarget {
    /** The maker's autostart or startup manager ([autostartPages]), else the app's info page. */
    AUTOSTART,

    /** Android's app info page, where Battery is (Unrestricted, Allow background activity, No restrictions). */
    APP_INFO,

    /** Samsung's battery page with Background usage limits (Never sleeping apps), else the app's info page. */
    SAMSUNG_BATTERY,

    /** Nothing to open: done in Recents. */
    NONE,
}

data class KeepStep(@StringRes val title: Int, @StringRes val text: Int, val target: KeepTarget)

private val battery = KeepStep(R.string.keep_battery_title, R.string.keep_battery_text, KeepTarget.APP_INFO)
private val lockInRecents = KeepStep(R.string.keep_lock_title, R.string.keep_lock_text, KeepTarget.NONE)

fun keepRunningSteps(brand: Brand): List<KeepStep> = when (brand) {
    Brand.XIAOMI -> listOf(
        KeepStep(R.string.keep_autostart_title, R.string.keep_xiaomi_autostart_text, KeepTarget.AUTOSTART),
        KeepStep(R.string.keep_battery_title, R.string.keep_xiaomi_battery_text, KeepTarget.APP_INFO),
        lockInRecents,
    )
    Brand.COLOROS -> listOf(
        KeepStep(R.string.keep_autolaunch_title, R.string.keep_coloros_autostart_text, KeepTarget.AUTOSTART),
        KeepStep(R.string.keep_battery_title, R.string.keep_coloros_battery_text, KeepTarget.APP_INFO),
        lockInRecents,
    )
    Brand.VIVO -> listOf(
        KeepStep(R.string.keep_autostart_title, R.string.keep_vivo_autostart_text, KeepTarget.AUTOSTART),
        KeepStep(R.string.keep_battery_title, R.string.keep_vivo_battery_text, KeepTarget.APP_INFO),
        lockInRecents,
    )
    Brand.SAMSUNG -> listOf(
        battery,
        KeepStep(R.string.keep_samsung_sleeping_title, R.string.keep_samsung_sleeping_text, KeepTarget.SAMSUNG_BATTERY),
        lockInRecents,
    )
    Brand.GENERIC -> listOf(battery)
}

/** Brands whose phones are known to stop the service: setup and the tracking notice point them here. */
fun stopsServices(brand: Brand): Boolean = brand != Brand.GENERIC

/**
 * The maker's own pages, tried in order (they move between OS versions, and some aren't exported, so each start can
 * fail, and the screen then opens the app's info page). These are the names commonly used by other apps; none has
 * been tried on a real phone of that make yet.
 */
fun autostartPages(brand: Brand): List<Pair<String, String>> = when (brand) {
    Brand.XIAOMI -> listOf(
        "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity",
    )
    Brand.COLOROS -> listOf(
        "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
        "com.coloros.safecenter" to "com.coloros.safecenter.startupapp.StartupAppListActivity",
        "com.oppo.safe" to "com.oppo.safe.permission.startup.StartupAppListActivity",
        "com.oneplus.security" to "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity",
    )
    Brand.VIVO -> listOf(
        "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
        "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager",
        "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity",
    )
    Brand.SAMSUNG -> listOf(
        "com.samsung.android.lool" to "com.samsung.android.sm.battery.ui.BatteryActivity",
    )
    Brand.GENERIC -> emptyList()
}
