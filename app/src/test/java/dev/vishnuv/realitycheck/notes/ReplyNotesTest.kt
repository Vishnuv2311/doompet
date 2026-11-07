package dev.vishnuv.realitycheck.notes

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.feedback.Reply
import dev.vishnuv.realitycheck.util.english
import dev.vishnuv.realitycheck.util.txt
import org.junit.Assert.assertEquals
import org.junit.Test

class ReplyNotesTest {
    @Test fun `a short reply is the text`() {
        assertEquals("Thank you! Found it.", english(replyNoteText(Reply("a", "Thank you! Found it.", 1))))
    }

    @Test fun `a long reply ends in an ellipsis at 80`() {
        val text = english(replyNoteText(Reply("a", "x".repeat(200), 1)))
        assertEquals(80, text.length)
        assertEquals("x".repeat(79) + "…", text)
        assertEquals("y".repeat(80), english(replyNoteText(Reply("a", "y".repeat(80), 1))))
    }

    @Test fun `no reply gives the plain line`() {
        assertEquals(txt(R.string.about_reply_note_plain), replyNoteText(null))
        assertEquals("Tap to read it.", english(replyNoteText(null)))
    }
}
