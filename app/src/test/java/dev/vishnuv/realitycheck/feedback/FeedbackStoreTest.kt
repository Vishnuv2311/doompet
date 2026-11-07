package dev.vishnuv.realitycheck.feedback

import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

class FeedbackStoreTest {
    private lateinit var dir: File
    private lateinit var file: File

    @Before fun setUp() {
        dir = Files.createTempDirectory("feedback").toFile()
        file = File(dir, "chat.json")
    }

    @After fun tearDown() { dir.deleteRecursively() }

    @Test fun savesAndLoads() {
        val chat = FeedbackChat(
            threadId = "t", secret = "s", lastReplyAt = 9, pushToken = "tok", askedNotifications = true,
            messages = listOf(ChatMessage("m", "hi", true, 5, Delivery.NOT_SENT, false)),
        )
        FeedbackStore(file).save(chat)
        assertEquals(chat, FeedbackStore(file).load())
        assertEquals(listOf("chat.json"), dir.list()!!.toList())
    }

    @Test fun badFileReadsEmpty() {
        assertEquals(FeedbackChat(), FeedbackStore(file).load())
        file.writeText("{not json")
        assertEquals(FeedbackChat(), FeedbackStore(file).load())
    }

    @Test fun clearLeavesEmpty() {
        val store = FeedbackStore(file)
        store.save(FeedbackChat(threadId = "t"))
        store.clear()
        assertFalse(file.exists())
        assertEquals(FeedbackChat(), store.load())
    }
}
