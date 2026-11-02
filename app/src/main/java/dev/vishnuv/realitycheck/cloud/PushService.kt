package dev.vishnuv.realitycheck.cloud

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

// Data messages from Our AI: a job finished or failed. Downloading is left to WorkManager.
@AndroidEntryPoint
class PushService : FirebaseMessagingService() {
    @Inject lateinit var account: Account
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        scope.launch { runCatching { account.savePushToken(token) } }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val jobId = message.data["jobId"] ?: return
        val type = message.data["type"]
        if (type != "job" && type != "scene") return
        when (message.data["status"]) {
            "done" -> if (type == "scene") ResultsWorker.enqueueScene(this, jobId) else ResultsWorker.enqueue(this, jobId)
            "failed" -> Notifications.failed(this, null)
        }
    }
}
