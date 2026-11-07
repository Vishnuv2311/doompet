package dev.vishnuv.realitycheck.feedback

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class FakeApi : FeedbackApi {
    class Sent(val threadId: String, val secret: String, val messageId: String, val text: String, val kind: FeedbackKind?, val token: String?)
    val sent = mutableListOf<Sent>()
    var sendResult: SendResult = SendResult.Sent(1)
    var readCalls = 0
    var readTokens = mutableListOf<String?>()
    var replies: List<Reply> = emptyList()
    var readFails = false
    var deleteFails = false
    var deleteCalls = 0

    override suspend fun send(threadId: String, secret: String, messageId: String, text: String, kind: FeedbackKind?, pushToken: String?): SendResult {
        sent += Sent(threadId, secret, messageId, text, kind, pushToken)
        return sendResult
    }

    override suspend fun read(threadId: String, secret: String, after: Long, pushToken: String?): List<Reply> {
        readCalls++
        readTokens += pushToken
        if (readFails) throw java.io.IOException("down")
        return replies
    }

    override suspend fun delete(threadId: String, secret: String) {
        deleteCalls++
        if (deleteFails) throw java.io.IOException("down")
    }
}

class FeedbackBoxTest {
    private val hour = 60 * 60 * 1000L
    private lateinit var dir: File
    private lateinit var file: File
    private val api = FakeApi()
    private var clock = 10 * hour
    private var counter = 0
    private var tokenSource: suspend () -> String? = { null }
    private var tokenCalls = 0

    @Before fun setUp() {
        dir = Files.createTempDirectory("feedback").toFile()
        file = File(dir, "chat.json")
    }

    @After fun tearDown() { dir.deleteRecursively() }

    private fun box(writer: CoroutineDispatcher = Dispatchers.Unconfined) = FeedbackBox(
        FeedbackStore(file), api,
        ids = { "%032x".format(++counter) },
        now = { clock },
        token = { tokenCalls++; tokenSource() },
        writer = writer,
    )

    @Test fun savesWaitForTheWriterAndWriteTheLatestChat() {
        val disk = TestCoroutineScheduler()
        val b = box(StandardTestDispatcher(disk))
        b.tokenChanged("first")
        b.tokenChanged("second")
        assertFalse(file.exists())
        disk.advanceUntilIdle()
        assertEquals("second", FeedbackStore(file).load().pushToken)
    }

    @Test fun deleteAfterAPendingSaveLeavesNoFile() = runTest {
        val disk = TestCoroutineScheduler()
        val b = box(StandardTestDispatcher(disk))
        b.send("hello", null)
        assertTrue(b.delete())
        disk.advanceUntilIdle()
        assertFalse(file.exists())
    }

    @Test fun firstSendMakesIdsAndSendsTheKind() = runTest {
        val b = box()
        b.send("  it crashes ", FeedbackKind.BUG)
        val call = api.sent.single()
        assertEquals(32, call.threadId.length)
        assertEquals(32, call.secret.length)
        assertEquals(32, call.messageId.length)
        assertEquals("it crashes", call.text)
        assertEquals(FeedbackKind.BUG, call.kind)
        val chat = b.chat.value
        assertEquals(call.threadId, chat.threadId)
        assertEquals(call.secret, chat.secret)
        assertEquals(Delivery.SENT, chat.messages.single().delivery)
        assertEquals(call.messageId, chat.messages.single().id)
        assertNull(b.problem.value)
        assertEquals(chat, FeedbackStore(file).load())
    }

    @Test fun secondSendKeepsIdsAndSendsNoKind() = runTest {
        val b = box()
        b.send("one", FeedbackKind.IDEA)
        b.send("two", FeedbackKind.IDEA)
        assertEquals(api.sent[0].threadId, api.sent[1].threadId)
        assertEquals(api.sent[0].secret, api.sent[1].secret)
        assertNull(api.sent[1].kind)
        assertEquals(2, b.chat.value.messages.size)
    }

    @Test fun failedSendKeepsTheWordsAsNotSent() = runTest {
        api.sendResult = SendResult.Failed
        val b = box()
        b.send("words", null)
        assertEquals(FeedbackProblem.NOT_SENT, b.problem.value)
        assertEquals(Delivery.NOT_SENT, b.chat.value.messages.single().delivery)
        assertEquals("words", b.chat.value.messages.single().text)
    }

    @Test fun limitSaysLimitAndKeepsTheWords() = runTest {
        api.sendResult = SendResult.Limit
        val b = box()
        b.send("words", null)
        assertEquals(FeedbackProblem.LIMIT, b.problem.value)
        assertEquals(Delivery.NOT_SENT, b.chat.value.messages.single().delivery)
    }

    @Test fun retryUsesTheSameMessageId() = runTest {
        api.sendResult = SendResult.Failed
        val b = box()
        b.send("words", FeedbackKind.BUG)
        val id = b.chat.value.messages.single().id
        api.sendResult = SendResult.Sent(2)
        b.retry(id)
        assertEquals(2, api.sent.size)
        assertEquals(id, api.sent[1].messageId)
        assertEquals("words", api.sent[1].text)
        assertEquals(FeedbackKind.BUG, api.sent[1].kind)
        assertEquals(1, b.chat.value.messages.size)
        assertEquals(Delivery.SENT, b.chat.value.messages.single().delivery)
        assertNull(b.problem.value)
    }

    @Test fun aSendInterruptedByDeathShowsNotSentOnReturn() = runTest {
        FeedbackStore(file).save(
            FeedbackChat(threadId = "t", secret = "s", messages = listOf(ChatMessage("m", "lost?", true, 1, Delivery.SENDING))),
        )
        val b = box()
        assertEquals(Delivery.NOT_SENT, b.chat.value.messages.single().delivery)
        assertEquals("lost?", b.chat.value.messages.single().text)
    }

    @Test fun noThreadMeansNoCallToTheServer() = runTest {
        val b = box()
        assertEquals(emptyList<Reply>(), b.checkReplies(force = true))
        assertEquals(0, api.readCalls)
    }

    @Test fun aThreadNotYetOnTheServerIsNotChecked() = runTest {
        tokenSource = { "tok" }
        api.sendResult = SendResult.Failed
        val b = box()
        b.send("hi", FeedbackKind.IDEA)
        assertEquals(emptyList<Reply>(), b.checkReplies(force = true))
        assertEquals(0, api.readCalls)
        api.sendResult = SendResult.Sent(5)
        b.retry(b.chat.value.messages.single().id)
        assertEquals("tok", api.sent.last().token)
    }

    @Test fun theFirstMessageToReachTheServerCarriesTheToken() = runTest {
        // A chat saved by an older build that marked the token as sent before the thread existed
        FeedbackStore(file).save(
            FeedbackChat(
                threadId = "t", secret = "s", pushToken = "tok", tokenSent = "tok",
                messages = listOf(ChatMessage("m", "hi", true, 1, Delivery.NOT_SENT)),
            ),
        )
        val b = box()
        b.retry("m")
        assertEquals("tok", api.sent.single().token)
    }

    @Test fun checkIsSpacedUnlessForced() = runTest {
        val b = box()
        b.send("hi", null)
        api.replies = listOf(Reply("r1", "hey", clock))
        assertEquals(1, b.checkReplies().size)
        assertEquals(1, api.readCalls)
        clock += 1000
        assertTrue(b.checkReplies().isEmpty())
        assertEquals(1, api.readCalls)
        b.checkReplies(force = true)
        assertEquals(2, api.readCalls)
        clock += 6 * hour
        b.checkReplies()
        assertEquals(3, api.readCalls)
    }

    @Test fun failedCheckReturnsNothingAndKeepsTheChat() = runTest {
        val b = box()
        b.send("hi", null)
        val before = b.chat.value
        api.readFails = true
        assertTrue(b.checkReplies(force = true).isEmpty())
        assertEquals(before, b.chat.value)
    }

    @Test fun aPushForAnotherOrDeletedThreadDoesNothing() = runTest {
        val b = box()
        b.send("hi", null)
        val old = b.chat.value.threadId!!
        assertEquals(PushOutcome.NotOurs, b.onPush("someoneelse"))
        assertEquals(0, api.readCalls)
        assertTrue(b.delete())
        assertEquals(PushOutcome.NotOurs, b.onPush(old))
        assertEquals(0, api.readCalls)
        assertEquals(FeedbackChat(), FeedbackStore(file).load())
        assertEquals(FeedbackChat(), b.chat.value)
    }

    @Test fun aPushWhoseReadFailsSaysFailed() = runTest {
        val b = box()
        b.send("hi", null)
        val before = b.chat.value
        api.readFails = true
        assertEquals(PushOutcome.Failed, b.onPush(before.threadId!!))
        assertEquals(before, b.chat.value)
    }

    @Test fun aPushForOurThreadReturnsTheNewReplies() = runTest {
        val b = box()
        b.send("hi", null)
        api.replies = listOf(Reply("r1", "hey", clock))
        val out = b.onPush(b.chat.value.threadId!!)
        assertEquals(PushOutcome.Replies(listOf(Reply("r1", "hey", clock))), out)
        assertEquals(1, b.chat.value.unread())
    }

    @Test fun replyReadTwiceCountsOnce() = runTest {
        val b = box()
        b.send("hi", null)
        api.replies = listOf(Reply("r1", "hey", 5))
        assertEquals(1, b.checkReplies(force = true).size)
        assertTrue(b.checkReplies(force = true).isEmpty())
        assertEquals(1, b.chat.value.unread())
        assertEquals(2, b.chat.value.messages.size)
    }

    @Test fun tokenGoesOnceWhenItChanges() = runTest {
        val b = box()
        b.tokenChanged("t1")
        b.send("one", null)
        b.send("two", null)
        b.tokenChanged("t2")
        b.send("three", null)
        assertEquals(listOf<String?>("t1", null, "t2"), api.sent.map { it.token })
        assertEquals(0, tokenCalls)
    }

    @Test fun tokenIsFetchedOnceWhenNoneIsKnown() = runTest {
        tokenSource = { "fetched" }
        val b = box()
        b.send("one", null)
        b.send("two", null)
        assertEquals(1, tokenCalls)
        assertEquals(listOf<String?>("fetched", null), api.sent.map { it.token })
        assertEquals("fetched", b.chat.value.pushToken)
    }

    @Test fun aThrowingTokenSourceStillSendsWithNull() = runTest {
        tokenSource = { throw IllegalStateException("no play services") }
        val b = box()
        b.send("one", null)
        assertEquals(1, api.sent.size)
        assertNull(api.sent.single().token)
        assertEquals(Delivery.SENT, b.chat.value.messages.single().delivery)
        assertNull(b.chat.value.pushToken)
    }

    @Test fun failedDeleteKeepsTheChat() = runTest {
        val b = box()
        b.send("hi", null)
        val before = b.chat.value
        api.deleteFails = true
        assertEquals(false, b.delete())
        assertEquals(FeedbackProblem.DELETE_FAILED, b.problem.value)
        assertEquals(before, b.chat.value)
        assertEquals(before, FeedbackStore(file).load())
    }

    @Test fun markSeenAndAskedNotificationsAreSaved() = runTest {
        val b = box()
        b.send("hi", null)
        api.replies = listOf(Reply("r1", "hey", 5))
        b.checkReplies(force = true)
        b.markSeen()
        b.markAskedNotifications()
        val saved = FeedbackStore(file).load()
        assertEquals(0, saved.unread())
        assertTrue(saved.askedNotifications)
    }

    @Test fun aFailedUnforcedCheckStillCountsAsChecked() = runTest {
        val b = box()
        b.send("hi", null)
        clock += 7 * hour
        api.readFails = true
        val before = api.readCalls
        assertTrue(b.checkReplies().isEmpty())
        clock += hour
        assertTrue(b.checkReplies().isEmpty())
        assertEquals(before + 1, api.readCalls)
        b.checkReplies(force = true)
        assertEquals(before + 2, api.readCalls)
    }

    @Test fun aSentMessageTakesTheServersTime() = runTest {
        api.sendResult = SendResult.Sent(5 * hour) // the phone's clock (10 h) is ahead
        val b = box()
        b.send("hi", null)
        api.replies = listOf(Reply("r1", "answer", 6 * hour))
        b.checkReplies(force = true)
        val messages = b.chat.value.messages
        assertEquals(5 * hour, messages.first().at)
        assertEquals(listOf(true, false), messages.map { it.mine })
    }
}
