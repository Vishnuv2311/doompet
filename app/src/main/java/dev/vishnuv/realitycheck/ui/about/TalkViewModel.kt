package dev.vishnuv.realitycheck.ui.about

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vishnuv.realitycheck.feedback.Delivery
import dev.vishnuv.realitycheck.feedback.FeedbackBox
import dev.vishnuv.realitycheck.feedback.FeedbackKind
import dev.vishnuv.realitycheck.stats.StatEvent
import dev.vishnuv.realitycheck.stats.Stats
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class TalkViewModel @Inject constructor(private val box: FeedbackBox) : ViewModel() {
    val chat = box.chat
    val problem = box.problem

    /** Looks for replies now, whenever the chat opens. */
    fun open() {
        viewModelScope.launch { box.checkReplies(force = true) }
    }

    /** [onSent] runs on the main thread once the message has gone through. */
    fun send(text: String, kind: FeedbackKind?, onSent: () -> Unit) {
        viewModelScope.launch {
            val before = box.chat.value.messages.size
            box.send(text, kind)
            val message = box.chat.value.messages.drop(before).firstOrNull { it.mine }
            if (message?.delivery == Delivery.SENT) sent(onSent)
        }
    }

    fun retry(messageId: String, onSent: () -> Unit) {
        viewModelScope.launch {
            box.retry(messageId)
            if (box.chat.value.messages.firstOrNull { it.id == messageId }?.delivery == Delivery.SENT) sent(onSent)
        }
    }

    private fun sent(onSent: () -> Unit) {
        Stats.log(StatEvent.FeedbackSent)
        onSent()
    }

    fun markSeen() = box.markSeen()

    fun markAskedNotifications() = box.markAskedNotifications()

    /** True when the conversation is gone. */
    suspend fun delete(): Boolean = box.delete()
}
