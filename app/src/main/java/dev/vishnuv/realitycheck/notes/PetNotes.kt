package dev.vishnuv.realitycheck.notes

import dev.vishnuv.realitycheck.util.text
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.ui.MainActivity

/**
 * The pet's own notifications, each kind on its own channel in the "Your pet" group, so people can turn any of
 * them off in Android's settings and keep the rest:
 * - morning: how yesterday went, once a day at 9:00 (MorningReport)
 * - heads_up: 10 reels left, and the last reel, posted by the reel service as they're counted
 * - tracking: DoomPet stopped watching (health/DailyCheck's TrackingNotice)
 * Channels are made at app start, so they're in Android's settings before the first note.
 */
object PetNotes {
    const val GROUP = "pet"
    const val MORNING = "morning"
    const val HEADS_UP = "heads_up"
    const val TRACKING = "tracking"

    private const val ID_MORNING = 20
    private const val ID_HEADS_UP = 21

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannelGroup(NotificationChannelGroup(GROUP, context.getString(R.string.channel_group_pet)))
        manager.createNotificationChannels(
            listOf(
                channel(context, MORNING, R.string.channel_morning, R.string.channel_morning_about, NotificationManager.IMPORTANCE_DEFAULT),
                // High: it drops down over the reel app, which is the point
                channel(context, HEADS_UP, R.string.channel_heads_up, R.string.channel_heads_up_about, NotificationManager.IMPORTANCE_HIGH),
                channel(context, TRACKING, R.string.channel_tracking, R.string.channel_tracking_about, NotificationManager.IMPORTANCE_DEFAULT),
            ),
        )
    }

    private fun channel(context: Context, id: String, name: Int, about: Int, importance: Int) =
        NotificationChannel(id, context.getString(name), importance).apply {
            description = context.getString(about)
            group = GROUP
        }

    // Whether Android lets the app post at all (Android 13+ asks; before that it's on unless turned off)
    fun allowed(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun morning(context: Context, note: MorningNote, picture: Bitmap?) =
        post(context, MORNING, ID_MORNING, context.text(note.title), context.text(note.body), picture)

    fun headsUp(context: Context, note: HeadsUpNote, picture: Bitmap?) =
        post(context, HEADS_UP, ID_HEADS_UP, context.text(note.title), context.text(note.body), picture)

    // Android's page for this app's notifications, where each channel can be turned off
    fun settingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun post(context: Context, channel: String, id: Int, title: String, text: String, picture: Bitmap?) {
        if (!allowed(context)) return
        val open = PendingIntent.getActivity(
            context,
            id,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_doompet)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setLargeIcon(picture)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(if (channel == HEADS_UP) NotificationCompat.CATEGORY_REMINDER else NotificationCompat.CATEGORY_STATUS)
            .build()
        try {
            @Suppress("MissingPermission")
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (e: SecurityException) {
            // Turned off between the check and the post
        }
    }
}
