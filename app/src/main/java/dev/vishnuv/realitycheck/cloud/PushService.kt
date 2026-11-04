package dev.vishnuv.realitycheck.cloud

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

// Data messages from Our AI: a job finished or failed. Downloading is left to WorkManager. And from the market: a
// submission went live, was refused or was taken out.
@AndroidEntryPoint
class PushService : FirebaseMessagingService() {
    @Inject lateinit var account: Account
    @Inject lateinit var market: Market
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        scope.launch { runCatching { account.savePushToken(token) } }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        if (message.data["kind"] == "market") {
            val submissionId = message.data["submissionId"] ?: return
            val status = message.data["status"] ?: return
            MarketNotices.show(this, submissionId, status, market.links.localIdForSubmission(submissionId))
            return
        }
        if (message.data["type"] != "scene") return
        val jobId = message.data["jobId"] ?: return
        when (message.data["status"]) {
            "done" -> ResultsWorker.enqueueScene(this, jobId)
            "failed" -> Notifications.failed(this, null)
        }
    }
}
