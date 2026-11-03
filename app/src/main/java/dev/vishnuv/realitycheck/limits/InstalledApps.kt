package dev.vishnuv.realitycheck.limits

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

data class InstalledApp(val packageName: String, val label: String)

/**
 * The apps the user can open from a launcher. Needs the launcher `<queries>` intent on API 30+, or it
 * sees only some of them. Every call blocks: call it on Dispatchers.IO.
 */
class InstalledApps @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val pm get() = context.packageManager

    fun list(): List<InstalledApp> {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return queryActivities(pm, launcher)
            .distinctBy { it.activityInfo.packageName }
            .map { InstalledApp(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
    }

    fun label(packageName: String): String = try {
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        packageName
    }

    // Rasterised here so a row never draws an adaptive icon while scrolling; call off the main thread.
    fun icon(packageName: String, px: Int): ImageBitmap? = try {
        pm.getApplicationIcon(packageName).toBitmap(px, px).asImageBitmap()
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }
}

@Suppress("DEPRECATION")
internal fun queryActivities(pm: PackageManager, intent: Intent): List<ResolveInfo> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
    } else {
        pm.queryIntentActivities(intent, 0)
    }
