package dev.vishnuv.realitycheck.cloud

import dev.vishnuv.realitycheck.util.str
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.market.marketNoticeTitle
import dev.vishnuv.realitycheck.ui.MainActivity

// The market's one notice: a submission went live, was refused, or was taken out. The words are fixed; no listing
// text, handle or idea goes in. A tap opens the scene's page, or the Scenes screen when this phone doesn't know it.
object MarketNotices {
    private const val CHANNEL = "market"

    // localId: the scene this phone sent (null when it has none), whose page the tap opens
    fun show(context: Context, submissionId: String, status: String, localId: String?) {
        val title = marketNoticeTitle(status) ?: return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val id = submissionId.hashCode()
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Market", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            context,
            id,
            Intent(context, MainActivity::class.java).apply {
                if (localId != null) putExtra(MainActivity.EXTRA_OPEN_SCENE, localId) else putExtra(MainActivity.EXTRA_OPEN_SCENES, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_doompet)
            .setContentTitle(title)
            .setContentText(str(R.string.market_notices_tap_to_open_it))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(id, notification)
    }
}
