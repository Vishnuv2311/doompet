package dev.vishnuv.realitycheck.cloud

import android.os.Build
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import dev.vishnuv.realitycheck.BuildConfig
import dev.vishnuv.realitycheck.feedback.FeedbackApi
import dev.vishnuv.realitycheck.feedback.FeedbackKind
import dev.vishnuv.realitycheck.feedback.Reply
import dev.vishnuv.realitycheck.feedback.SendResult
import dev.vishnuv.realitycheck.stats.Stats
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/**
 * Talk to DoomPet's three callables. They work signed out and never read who is calling: the thread's id and
 * secret are the only identity. Nothing here logs a message, the secret or a push token.
 */
@Singleton
class FeedbackFunctions @Inject constructor() : FeedbackApi {
    private val functions get() = FirebaseFunctions.getInstance()

    override suspend fun send(threadId: String, secret: String, messageId: String, text: String, kind: FeedbackKind?, pushToken: String?): SendResult {
        val request = buildMap<String, Any> {
            put("threadId", threadId)
            put("secret", secret)
            put("messageId", messageId)
            put("text", text)
            if (kind != null) put("kind", kind.wire)
            if (pushToken != null) put("pushToken", pushToken)
            put("appVersion", BuildConfig.VERSION_NAME)
            put("sdk", Build.VERSION.SDK_INT)
            put("model", Build.MODEL)
        }
        return try {
            val data = functions.getHttpsCallable("sendFeedback", ONE_USE_TOKEN).call(request).await().getData() as? Map<*, *>
            val at = (data?.get("at") as? Number)?.toLong()
            if (data?.get("sent") == true && at != null) SendResult.Sent(at) else SendResult.Failed
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFunctionsException) {
            if (e.code == FirebaseFunctionsException.Code.RESOURCE_EXHAUSTED) SendResult.Limit
            else {
                Stats.error("feedback send", e)
                SendResult.Failed
            }
        } catch (e: Exception) {
            Stats.error("feedback send", e)
            SendResult.Failed
        }
    }

    override suspend fun read(threadId: String, secret: String, after: Long, pushToken: String?): List<Reply> {
        val request = buildMap<String, Any> {
            put("threadId", threadId)
            put("secret", secret)
            put("after", after)
            if (pushToken != null) put("pushToken", pushToken)
        }
        val data = functions.getHttpsCallable("readFeedback").call(request).await().getData() as? Map<*, *>
        val replies = data?.get("replies") as? List<*> ?: error("No replies list")
        return replies.mapNotNull { item ->
            val map = item as? Map<*, *> ?: return@mapNotNull null
            val id = map["id"] as? String ?: return@mapNotNull null
            val text = map["text"] as? String ?: return@mapNotNull null
            val at = (map["at"] as? Number)?.toLong() ?: return@mapNotNull null
            Reply(id, text, at)
        }
    }

    override suspend fun delete(threadId: String, secret: String) {
        functions.getHttpsCallable("deleteFeedback").call(mapOf("threadId" to threadId, "secret" to secret)).await()
    }
}
