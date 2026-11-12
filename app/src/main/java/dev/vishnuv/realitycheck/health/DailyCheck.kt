package dev.vishnuv.realitycheck.health

import android.Manifest
import android.app.PendingIntent
import dev.vishnuv.realitycheck.ui.onboarding.guide.brandOf
import dev.vishnuv.realitycheck.ui.onboarding.guide.stopsServices
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.data.SettingsRepository
import dev.vishnuv.realitycheck.data.WatchDayDao
import dev.vishnuv.realitycheck.notes.PetNotes
import dev.vishnuv.realitycheck.widget.PetWidgets
import dev.vishnuv.realitycheck.remote.RemoteConfigs
import dev.vishnuv.realitycheck.stats.StatEvent
import dev.vishnuv.realitycheck.stats.Stats
import dev.vishnuv.realitycheck.ui.MainActivity
import dev.vishnuv.realitycheck.util.PermissionUtils
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/**
 * Twice a day, whatever else is happening: refreshes the server's config (RemoteConfigs), logs how each reel
 * app's detector did on finished days (DetectHealth), and tells the user if tracking has stopped
 * (TrackingCheck). One job, no network requirement (the config refresh just fails offline), no polling.
 */
class DailyCheck(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Deps {
        fun settings(): SettingsRepository
        fun watchDays(): WatchDayDao
        fun remote(): RemoteConfigs
    }

    override suspend fun doWork(): Result {
        val deps = EntryPointAccessors.fromApplication(applicationContext, Deps::class.java)
        val today = LocalDate.now()
        step("config refresh") { deps.remote().refresh(force = true) }
        step("detector health") { DetectHealth(applicationContext).flush(today.toString()) }
        step("tracking check") { checkTracking(deps, today) }
        // A widget left alone still shows whether tracking is on
        step("widget") { PetWidgets.refresh(applicationContext) }
        return Result.success()
    }

    private suspend fun checkTracking(deps: Deps, today: LocalDate) {
        val yesterday = today.minusDays(1)
        val watched = deps.watchDays().between(yesterday.toString(), today.toString()).first().toSet()
        val enabled = PermissionUtils.isReelServiceEnabled(applicationContext)
        val state = trackingState(
            TrackingFacts(
                onboarded = deps.settings().firstLaunch.first().done,
                everConnected = deps.watchDays().firstDay().first() != null,
                enabled = enabled,
                watchedToday = today.toString() in watched,
                watchedYesterday = yesterday.toString() in watched,
            ),
        )
        val prefs = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val log = WarnLog(prefs.getLong(LAST_DAY, -1).takeIf { it >= 0 }, prefs.getInt(IN_A_ROW, 0))
        if (state == TrackingState.FINE) {
            if (log != WarnLog.RESET) prefs.edit().remove(LAST_DAY).remove(IN_A_ROW).apply()
            TrackingNotice.cancel(applicationContext)
            return
        }
        val day = today.toEpochDay()
        if (!log.shouldWarn(state, day)) return
        Stats.log(StatEvent.TrackingLost(enabled))
        if (TrackingNotice.post(applicationContext, state)) {
            val next = log.warned(day)
            prefs.edit().putLong(LAST_DAY, next.lastDay ?: day).putInt(IN_A_ROW, next.inARow).apply()
        }
    }

    // One failed step never stops the others
    private suspend fun step(what: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Stats.error("daily check: $what", e)
        }
    }

    companion object {
        private const val NAME = "daily-check"
        private const val PREFS = "tracking_check"
        private const val LAST_DAY = "last_warn_day"
        private const val IN_A_ROW = "warns_in_a_row"

        // From Application.onCreate: KEEP, so an app start never moves the schedule
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<DailyCheck>(12, TimeUnit.HOURS, 3, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}

// "I can't see your reels": DoomPet not working at all. Its own channel, so it can be muted on its own.
object TrackingNotice {
    private const val CHANNEL = PetNotes.TRACKING
    private const val ID = 10

    // False when notifications are off for the app (nothing was shown, so the warning isn't counted)
    fun post(context: Context, state: TrackingState): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        // The channel is made at app start (PetNotes.createChannels), in the "Your pet" group
        // Off: Home has the way back on. Stalled: Home would say it's on, so the disclosure screen, which then opens
        // Android's switch (never the switch itself, so the disclosure always comes first)
        val (text, intent) = when (state) {
            TrackingState.STALLED -> context.getString(R.string.tracking_stalled_text) to
                Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(MainActivity.EXTRA_OPEN_ACCESSIBILITY, true)
            else -> context.getString(R.string.tracking_off_text) to
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val open = PendingIntent.getActivity(context, ID, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_doompet)
            .setContentTitle(context.getString(R.string.tracking_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .apply {
                // Phones that stop apps to save battery: the steps that keep DoomPet on, as a second button
                if (stopsServices(brandOf(Build.MANUFACTURER))) {
                    val keep = Intent(context, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        .putExtra(MainActivity.EXTRA_OPEN_KEEP_RUNNING, true)
                    val keepOpen = PendingIntent.getActivity(context, ID + 1, keep, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                    addAction(0, context.getString(R.string.keep_notice_action), keepOpen)
                }
            }
            .build()
        return try {
            @Suppress("MissingPermission")
            NotificationManagerCompat.from(context).notify(ID, notification)
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        } catch (e: SecurityException) {
            false
        }
    }

    fun cancel(context: Context) = NotificationManagerCompat.from(context).cancel(ID)
}
