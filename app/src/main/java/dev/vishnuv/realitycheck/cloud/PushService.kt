package dev.vishnuv.realitycheck.cloud

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import dev.vishnuv.realitycheck.feedback.FeedbackBox
import dev.vishnuv.realitycheck.feedback.PushOutcome
import dev.vishnuv.realitycheck.notes.ReplyNotes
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
    @Inject lateinit var feedback: FeedbackBox
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        scope.launch { runCatching { account.savePushToken(token) } }
        feedback.tokenChanged(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        if (message.data["kind"] == "feedback") {
            val threadId = message.data["threadId"] ?: return
            // Read and note off the main thread; the push's wakeup is short, so this stays one quick call
            scope.launch {
                when (val outcome = feedback.onPush(threadId)) {
                    is PushOutcome.Replies -> outcome.new.lastOrNull()?.let { ReplyNotes.post(this@PushService, it) }
                    PushOutcome.Failed -> ReplyNotes.post(this@PushService, null)
                    PushOutcome.NotOurs -> Unit
                }
            }
            return
        }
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
            "failed" -> Notifications.failed(this)
        }
    }
}
