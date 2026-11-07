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
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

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
            // onMessageReceived runs off the main thread and the service stays alive until it returns, so the read
            // and the note happen here, within 8 s; past that the plain note goes out.
            val outcome = runBlocking { withTimeoutOrNull(8_000) { feedback.onPush(threadId) } }
            when (outcome) {
                is PushOutcome.Replies -> outcome.new.lastOrNull()?.let { ReplyNotes.post(this, it) }
                PushOutcome.Failed, null -> ReplyNotes.post(this, null)
                PushOutcome.NotOurs -> Unit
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
