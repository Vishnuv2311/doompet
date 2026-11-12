package dev.vishnuv.realitycheck.ui.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.UpdateAvailability
import dev.vishnuv.realitycheck.BuildConfig
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.remote.AppConfig
import dev.vishnuv.realitycheck.stats.StatEvent
import dev.vishnuv.realitycheck.stats.Stats
import dev.vishnuv.realitycheck.ui.components.RcAccentButton
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/**
 * Getting the user onto a newer version when config/app asks (RemoteConfigs). Below minVersion the app shows
 * only [UpdateRequiredScreen]; below nudgeVersion Play's own update screen is offered once per new version, and
 * backing out of it carries on as before. Play's in-app update works only for a copy installed from Play; any
 * other copy (debug, sideloaded) is sent to the Play listing instead.
 *
 * Built in the activity's constructor: the result launcher has to be registered before it starts.
 */
class Updates(private val activity: ComponentActivity) {
    private val manager by lazy { AppUpdateManagerFactory.create(activity) }
    private val launcher = activity.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {}

    /** The required update: Play's full-screen flow if it can, else the store. */
    suspend fun startRequired() {
        Stats.log(StatEvent.UpdateAsked(required = true))
        if (!startPlayFlow()) openStore(activity)
    }

    /** At most once per version Play offers, and only when config/app asks for it. */
    suspend fun nudgeIfDue(config: AppConfig) {
        if (!config.shouldNudge(BuildConfig.VERSION_CODE)) return
        val info = info() ?: return
        if (info.updateAvailability() != UpdateAvailability.UPDATE_AVAILABLE) return
        val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getInt(NUDGED, 0) >= info.availableVersionCode()) return
        prefs.edit().putInt(NUDGED, info.availableVersionCode()).apply()
        Stats.log(StatEvent.UpdateAsked(required = false))
        startPlayFlow(info)
    }

    /** From onResume: an update the user started and left (the app went to the background) carries on. */
    suspend fun resumeIfStarted() {
        val info = info() ?: return
        if (info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS) startPlayFlow(info)
    }

    private suspend fun startPlayFlow(known: com.google.android.play.core.appupdate.AppUpdateInfo? = null): Boolean {
        val info = known ?: info() ?: return false
        val available = info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE ||
            info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
        if (!available || !info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) return false
        return try {
            manager.startUpdateFlowForResult(info, launcher, AppUpdateOptions.newBuilder(AppUpdateType.IMMEDIATE).build())
        } catch (e: Exception) {
            Stats.error("in-app update didn't start", e)
            false
        }
    }

    // Null for a copy not installed from Play, offline, or no Play Store
    private suspend fun info() = try {
        manager.appUpdateInfo.await()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    companion object {
        private const val PREFS = "updates"
        private const val NUDGED = "nudged_for"

        fun openStore(context: Context) {
            val id = context.packageName
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$id")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: ActivityNotFoundException) {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$id")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }
}

// All the app shows below config/app's minVersion: nothing else in it is trusted to work with the server
@Composable
fun UpdateRequiredScreen(onUpdate: () -> Unit) {
    val c = RcTheme.colors
    // Centred when it fits; with large text or a landscape phone it scrolls, so the only button is never lost
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                stringResource(R.string.update_title),
                style = MaterialTheme.typography.headlineMedium,
                color = c.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.update_body), style = MaterialTheme.typography.bodyLarge, color = c.textSecondary, textAlign = TextAlign.Center)
            Spacer(Modifier.height(32.dp))
            RcAccentButton(stringResource(R.string.update_button), onUpdate, Modifier.fillMaxWidth())
        }
    }
}
