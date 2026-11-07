package dev.vishnuv.realitycheck.feedback

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

sealed interface SendResult {
    data class Sent(val at: Long) : SendResult
    data object Limit : SendResult
    data object Failed : SendResult
}

sealed interface PushOutcome {
    data object NotOurs : PushOutcome
    data class Replies(val new: List<Reply>) : PushOutcome
    data object Failed : PushOutcome
}

interface FeedbackApi {
    suspend fun send(threadId: String, secret: String, messageId: String, text: String, kind: FeedbackKind?, pushToken: String?): SendResult

    /** Throws on failure. */
    suspend fun read(threadId: String, secret: String, after: Long, pushToken: String?): List<Reply>

    /** Throws on failure. */
    suspend fun delete(threadId: String, secret: String)
}

/**
 * The chat's one owner. [ids] gives 32 lowercase hex characters; [token] fetches a push token when none
 * is known (null or a throw means the message goes without one). The file is written on [writer], one
 * write at a time, each with the latest chat, so the main thread never touches the disk for a change.
 */
class FeedbackBox(
    private val store: FeedbackStore,
    private val api: FeedbackApi,
    private val ids: () -> String,
    private val now: () -> Long,
    private val token: suspend () -> String?,
    writer: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1),
) {
    private val disk = CoroutineScope(SupervisorJob() + writer)
    private val state = MutableStateFlow(store.load().afterRestart())
    private val problemState = MutableStateFlow<FeedbackProblem?>(null)
    private val lock = Mutex()
    private val kinds = HashMap<String, FeedbackKind?>() // for a retry of a first message, kept in memory only

    val chat: StateFlow<FeedbackChat> = state.asStateFlow()
    val problem: StateFlow<FeedbackProblem?> = problemState.asStateFlow()

    private fun update(change: (FeedbackChat) -> FeedbackChat) {
        state.updateAndGet(change)
        disk.launch { store.save(state.value) }
    }

    private fun <T> MutableStateFlow<T>.updateAndGet(change: (T) -> T): T {
        while (true) {
            val old = value
            val next = change(old)
            if (compareAndSet(old, next)) return next
        }
    }

    suspend fun send(text: String, kind: FeedbackKind?) {
        if (!canSend(text)) return
        lock.withLock {
            val trimmed = text.trim()
            val before = state.value
            val first = before.messages.isEmpty()
            val id = ids()
            val threadId = before.threadId ?: ids()
            val secret = before.secret ?: ids()
            val sentKind = if (first) kind else null
            kinds[id] = sentKind
            problemState.value = null
            update {
                it.copy(
                    threadId = threadId, secret = secret,
                    messages = it.messages + ChatMessage(id, trimmed, mine = true, at = now(), delivery = Delivery.SENDING),
                )
            }
            deliver(id, trimmed, sentKind)
        }
    }

    suspend fun retry(messageId: String) {
        lock.withLock {
            val message = state.value.messages.firstOrNull { it.id == messageId && it.mine && it.delivery == Delivery.NOT_SENT } ?: return
            problemState.value = null
            setDelivery(messageId, Delivery.SENDING)
            deliver(messageId, message.text, kinds[messageId])
        }
    }

    private suspend fun deliver(messageId: String, text: String, kind: FeedbackKind?) {
        ensureToken()
        val chat = state.value
        val threadId = chat.threadId!!
        val secret = chat.secret!!
        // Until a message reaches the server there is no thread there to keep a token, so the first one always carries it
        val tokenToSend = chat.pushToken?.takeIf { !chat.onServer() || it != chat.tokenSent }
        val result = try {
            api.send(threadId, secret, messageId, text, kind, tokenToSend)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            SendResult.Failed
        }
        when (result) {
            is SendResult.Sent -> {
                kinds.remove(messageId)
                update { c ->
                    c.copy(
                        // The server's time, so the order doesn't depend on the phone's clock
                        messages = c.messages.map { if (it.id == messageId) it.copy(delivery = Delivery.SENT, at = result.at) else it },
                        tokenSent = tokenToSend ?: c.tokenSent,
                    )
                }
            }
            SendResult.Limit -> {
                setDelivery(messageId, Delivery.NOT_SENT)
                problemState.value = FeedbackProblem.LIMIT
            }
            SendResult.Failed -> {
                setDelivery(messageId, Delivery.NOT_SENT)
                problemState.value = FeedbackProblem.NOT_SENT
            }
        }
    }

    private suspend fun ensureToken() {
        if (state.value.pushToken != null) return
        val fetched = try {
            token()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (fetched != null) tokenChanged(fetched)
    }

    private fun setDelivery(messageId: String, delivery: Delivery) = update { c ->
        c.copy(messages = c.messages.map { if (it.id == messageId) it.copy(delivery = delivery) else it })
    }

    /** New replies; empty if there is no thread, the check isn't due (unless [force]) or it failed. */
    suspend fun checkReplies(force: Boolean = false): List<Reply> = lock.withLock {
        val chat = state.value
        // The server answers a thread it doesn't have like one with no replies, so a check before the first message
        // arrives would wrongly count the push token as delivered
        if (chat.threadId == null || !chat.onServer()) return emptyList()
        if (!force && !replyCheckDue(chat.lastCheck, now())) return emptyList()
        // A failed check also counts, so an offline phone doesn't call the server on every open
        read() ?: run {
            if (!force) update { it.copy(lastCheck = now()) }
            emptyList()
        }
    }

    suspend fun onPush(threadId: String): PushOutcome = lock.withLock {
        // Checked inside the lock, so a delete in flight settles first.
        if (state.value.threadId != threadId) return PushOutcome.NotOurs
        read()?.let { PushOutcome.Replies(it) } ?: PushOutcome.Failed
    }

    /** Reads and stores replies; null on failure. Call with the lock held. */
    private suspend fun read(): List<Reply>? {
        val chat = state.value
        val tokenToSend = chat.pushToken?.takeIf { it != chat.tokenSent }
        val replies = try {
            api.read(chat.threadId!!, chat.secret!!, chat.lastReplyAt, tokenToSend)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        }
        val known = chat.messages.mapTo(HashSet()) { it.id }
        val fresh = replies.filter { it.id !in known }.distinctBy { it.id }
        update { it.withReplies(replies).copy(lastCheck = now(), tokenSent = tokenToSend ?: it.tokenSent) }
        return fresh
    }

    /** True when the thread is gone from the server and the phone. */
    suspend fun delete(): Boolean = lock.withLock {
        val chat = state.value
        if (chat.threadId != null && chat.secret != null) {
            try {
                api.delete(chat.threadId, chat.secret)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                problemState.value = FeedbackProblem.DELETE_FAILED
                return false
            }
        }
        kinds.clear()
        problemState.value = null
        state.value = FeedbackChat()
        // Queued after any pending save, so nothing writes the chat back
        disk.launch { store.clear() }
        true
    }

    private fun FeedbackChat.onServer() = messages.any { it.mine && it.delivery == Delivery.SENT }

    fun tokenChanged(token: String) = update { it.copy(pushToken = token) }

    fun markSeen() = update { c -> c.copy(messages = c.messages.map { if (it.seen) it else it.copy(seen = true) }) }

    fun markAskedNotifications() = update { it.copy(askedNotifications = true) }
}
