package dev.vishnuv.realitycheck.cloud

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
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.ui.MainActivity

// Copies a finished Our AI job's images into the builder's tray in the background, then says so. Started
// by the push that the job is done, or when the app opens and finds a finished job it hasn't copied.
class ResultsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Deps {
        fun ourAi(): OurAi
    }

    override suspend fun doWork(): Result {
        val jobId = inputData.getString(JOB_ID) ?: return Result.failure()
        val ourAi = EntryPointAccessors.fromApplication(applicationContext, Deps::class.java).ourAi()
        if (inputData.getBoolean(SCENE, false)) {
            val localId = runCatching { ourAi.fetchScene(jobId) }.getOrElse { return if (runAttemptCount < 3) Result.retry() else Result.failure() }
            if (localId != null) Notifications.sceneReady(applicationContext)
            return Result.success()
        }
        val count = runCatching { ourAi.fetch(jobId) }.getOrElse { return if (runAttemptCount < 3) Result.retry() else Result.failure() }
        if (count > 0) Notifications.ready(applicationContext, count)
        return Result.success()
    }

    companion object {
        private const val JOB_ID = "jobId"
        private const val SCENE = "scene"

        fun enqueue(context: Context, jobId: String) {
            val request = OneTimeWorkRequestBuilder<ResultsWorker>()
                .setInputData(workDataOf(JOB_ID to jobId))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("results-$jobId", ExistingWorkPolicy.KEEP, request)
        }

        // A job can finish more than once, since each redo is a new revision. REPLACE, so the first fetch's finished
        // work doesn't swallow a redo's, and fetching twice is safe (OurAi.fetchScene).
        fun enqueueScene(context: Context, jobId: String) {
            val request = OneTimeWorkRequestBuilder<ResultsWorker>()
                .setInputData(workDataOf(JOB_ID to jobId, SCENE to true))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("scene-$jobId", ExistingWorkPolicy.REPLACE, request)
        }
    }
}

// The one notification channel: Our AI telling the user their scene is ready, or couldn't be made
object Notifications {
    private const val CHANNEL = "our_ai"

    // Replaces word of an earlier failure, which a retry has made stale
    fun ready(context: Context, count: Int) {
        NotificationManagerCompat.from(context).cancel(2)
        post(context, 1, "Your scene images are ready", "$count images are waiting in the scene builder. Tap to place them.")
    }

    fun sceneReady(context: Context) {
        NotificationManagerCompat.from(context).cancel(2)
        post(context, 1, "Your scene is ready", "Tap to see it play.")
    }

    fun failed(context: Context, reason: String?) =
        post(context, 2, "Couldn't make your scene", reason ?: "Something went wrong. If nothing was made, your credits are back.")

    private fun post(context: Context, id: Int, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Our AI scenes", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = PendingIntent.getActivity(
            context,
            id,
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_BUILDER, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(id, notification)
    }
}
