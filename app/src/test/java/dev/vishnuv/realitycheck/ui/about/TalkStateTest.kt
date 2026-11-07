package dev.vishnuv.realitycheck.ui.about

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.feedback.ChatMessage
import dev.vishnuv.realitycheck.feedback.Delivery
import dev.vishnuv.realitycheck.feedback.FeedbackChat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TalkStateTest {
    private fun mine(id: String, at: Long, delivery: Delivery = Delivery.SENT) =
        ChatMessage(id, "hello", mine = true, at = at, delivery = delivery)

    private fun reply(id: String, at: Long, seen: Boolean) =
        ChatMessage(id, "hi", mine = false, at = at, seen = seen)

    @Test fun dotsShowOnlyForAnUnseenReply() {
        assertNull(dotsFor(FeedbackChat()))
        assertNull(dotsFor(FeedbackChat(messages = listOf(mine("a", 1)))))
        val unseen = FeedbackChat(messages = listOf(mine("a", 1), reply("r1", 2, seen = false), reply("r2", 3, seen = false)))
        assertEquals("r1", dotsFor(unseen))
        val seen = FeedbackChat(messages = listOf(mine("a", 1), reply("r1", 2, seen = true)))
        assertNull(dotsFor(seen))
    }

    @Test fun gotItFollowsASentMessageOnly() {
        assertFalse(showGotIt(FeedbackChat()))
        assertTrue(showGotIt(FeedbackChat(messages = listOf(mine("a", 1)))))
        assertFalse(showGotIt(FeedbackChat(messages = listOf(mine("a", 1, Delivery.NOT_SENT)))))
        assertFalse(showGotIt(FeedbackChat(messages = listOf(mine("a", 1, Delivery.SENDING)))))
        assertFalse(showGotIt(FeedbackChat(messages = listOf(mine("a", 1), reply("r", 2, seen = true)))))
    }

    @Test fun hintChangesOnceThereIsAReply() {
        assertEquals(R.string.about_box_hint, boxHint(FeedbackChat()))
        assertEquals(R.string.about_box_hint, boxHint(FeedbackChat(messages = listOf(mine("a", 1)))))
        assertEquals(R.string.about_box_hint_back, boxHint(FeedbackChat(messages = listOf(mine("a", 1), reply("r", 2, seen = true)))))
    }

    @Test fun asksForNotificationsOnceAfterTheFirstSend() {
        val sent = FeedbackChat(messages = listOf(mine("a", 1)))
        assertTrue(shouldAskNotifications(sent, sdk = 33, allowed = false))
        assertFalse(shouldAskNotifications(sent.copy(askedNotifications = true), sdk = 33, allowed = false))
        assertFalse(shouldAskNotifications(sent, sdk = 32, allowed = false))
        assertFalse(shouldAskNotifications(sent, sdk = 33, allowed = true))
        assertFalse(shouldAskNotifications(FeedbackChat(), sdk = 33, allowed = false))
        assertFalse(shouldAskNotifications(FeedbackChat(messages = listOf(mine("a", 1, Delivery.NOT_SENT))), sdk = 33, allowed = false))
    }

    @Test fun afterTheLimitTryAgainIsNotOffered() {
        assertFalse(offerTryAgain(dev.vishnuv.realitycheck.feedback.FeedbackProblem.LIMIT))
        assertTrue(offerTryAgain(dev.vishnuv.realitycheck.feedback.FeedbackProblem.NOT_SENT))
        assertTrue(offerTryAgain(null))
    }
}
