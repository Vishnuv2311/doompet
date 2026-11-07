package dev.vishnuv.realitycheck.feedback

import kotlinx.serialization.Serializable

enum class FeedbackKind(val wire: String) { BUG("bug"), IDEA("idea"), OTHER("other") }

enum class Delivery { SENDING, SENT, NOT_SENT }

enum class FeedbackProblem { NOT_SENT, LIMIT, DELETE_FAILED }

/** A reply from the server. Untrusted text; never logged. */
data class Reply(val id: String, val text: String, val at: Long)

@Serializable
data class ChatMessage(
    val id: String,
    val text: String,
    val mine: Boolean,
    val at: Long,
    val delivery: Delivery = Delivery.SENT,
    val seen: Boolean = true,
)

@Serializable
data class FeedbackChat(
    val threadId: String? = null,
    val secret: String? = null,
    val messages: List<ChatMessage> = emptyList(),
    val lastReplyAt: Long = 0,
    val lastCheck: Long = 0,
    val pushToken: String? = null,
    val tokenSent: String? = null,
    val askedNotifications: Boolean = false,
)

const val MAX_FEEDBACK_CHARS = 2000
const val REPLY_CHECK_EVERY_MS = 6 * 60 * 60 * 1000L

fun canSend(text: String): Boolean = text.trim().length in 1..MAX_FEEDBACK_CHARS

fun FeedbackChat.unread(): Int = messages.count { !it.seen }

fun FeedbackChat.showKinds(): Boolean = messages.isEmpty()

/** Adds replies not already here (by id), unseen, in time order; ties keep arrival order. */
fun FeedbackChat.withReplies(replies: List<Reply>): FeedbackChat {
    val known = messages.mapTo(HashSet()) { it.id }
    val fresh = replies.filter { known.add(it.id) }
    if (fresh.isEmpty()) return this
    val added = fresh.map { ChatMessage(it.id, it.text, mine = false, at = it.at, delivery = Delivery.SENT, seen = false) }
    return copy(
        messages = (messages + added).sortedBy { it.at },
        lastReplyAt = maxOf(lastReplyAt, fresh.maxOf { it.at }),
    )
}

fun FeedbackChat.afterRestart(): FeedbackChat =
    if (messages.none { it.delivery == Delivery.SENDING }) this
    else copy(messages = messages.map { if (it.delivery == Delivery.SENDING) it.copy(delivery = Delivery.NOT_SENT) else it })

fun replyCheckDue(lastCheck: Long, now: Long): Boolean = now - lastCheck >= REPLY_CHECK_EVERY_MS
