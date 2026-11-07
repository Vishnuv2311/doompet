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

    fun send(text: String, kind: FeedbackKind?) {
        viewModelScope.launch {
            val before = box.chat.value.messages.size
            box.send(text, kind)
            val message = box.chat.value.messages.drop(before).firstOrNull { it.mine }
            if (message?.delivery == Delivery.SENT) Stats.log(StatEvent.FeedbackSent)
        }
    }

    fun retry(messageId: String) {
        viewModelScope.launch {
            box.retry(messageId)
            if (box.chat.value.messages.firstOrNull { it.id == messageId }?.delivery == Delivery.SENT) Stats.log(StatEvent.FeedbackSent)
        }
    }

    fun markSeen() = box.markSeen()

    fun markAskedNotifications() = box.markAskedNotifications()

    /** True when the conversation is gone. */
    suspend fun delete(): Boolean = box.delete()
}
