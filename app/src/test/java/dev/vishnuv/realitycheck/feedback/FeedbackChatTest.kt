package dev.vishnuv.realitycheck.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackChatTest {
    private val hour = 60 * 60 * 1000L

    @Test fun canSendTrimsAndCaps() {
        assertFalse(canSend("   "))
        assertTrue(canSend("a"))
        assertTrue(canSend("a".repeat(2000)))
        assertFalse(canSend("a".repeat(2001)))
        assertTrue(canSend("  hi  "))
    }

    @Test fun repliesDedupeById() {
        val r = Reply("r1", "hello", 100)
        val chat = FeedbackChat().withReplies(listOf(r)).withReplies(listOf(r))
        assertEquals(1, chat.messages.size)
        assertEquals(1, chat.unread())
        assertFalse(chat.messages[0].mine)
        assertFalse(chat.messages[0].seen)
        assertEquals(100L, chat.lastReplyAt)
    }

    @Test fun twoRepliesInOneMillisecondBothShow() {
        val chat = FeedbackChat().withReplies(listOf(Reply("a", "one", 50), Reply("b", "two", 50)))
        assertEquals(listOf("a", "b"), chat.messages.map { it.id })
        assertEquals(2, chat.unread())
        assertEquals(50L, chat.lastReplyAt)
    }

    @Test fun afterRestartMarksSendingNotSentAndKeepsWords() {
        val chat = FeedbackChat(
            messages = listOf(
                ChatMessage("m1", "words", true, 1, Delivery.SENDING),
                ChatMessage("m2", "done", true, 2, Delivery.SENT),
            ),
        ).afterRestart()
        assertEquals(Delivery.NOT_SENT, chat.messages[0].delivery)
        assertEquals("words", chat.messages[0].text)
        assertEquals(Delivery.SENT, chat.messages[1].delivery)
    }

    @Test fun showKindsOnlyBeforeAnyMessage() {
        assertTrue(FeedbackChat().showKinds())
        assertFalse(FeedbackChat(messages = listOf(ChatMessage("m", "x", true, 1))).showKinds())
    }

    @Test fun replyCheckDueAfterSixHours() {
        assertFalse(replyCheckDue(1000, 1000 + 6 * hour - 1))
        assertTrue(replyCheckDue(1000, 1000 + 6 * hour))
    }
}
