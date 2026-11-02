package dev.vishnuv.realitycheck.cloud

import org.junit.Assert.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ClientIdsTest {
    private var next = 0
    private val ids = ClientIds { "id${next++}" }

    // The call may have reached the server, so a retry must find the job it started instead of paying again
    @Test fun `the same request gets the same id until it succeeds`() {
        assertEquals(ids.idFor("make 10"), ids.idFor("make 10"))
    }

    @Test fun `a different request gets a new id`() {
        assertNotEquals(ids.idFor("make 10"), ids.idFor("make 20"))
    }

    @Test fun `after success the same request is a new job`() {
        val first = ids.idFor("make 10")
        ids.succeeded()
        assertNotEquals(first, ids.idFor("make 10"))
    }

    private class Refused : Exception()

    // Storage rules allow only one write to a job's photo, so a retry after a lost reply is refused
    @Test fun `a photo that landed but lost its reply counts as uploaded on the retry`() = runBlocking {
        var marked = false
        var attempts = 0
        suspend fun attempt() = uploadOnce(marked, refused = { it is Refused }, mark = { marked = true }) {
            attempts++
            throw if (attempts == 1) IllegalStateException("reply lost") else Refused()
        }
        assertThrows(IllegalStateException::class.java) { runBlocking { attempt() } }
        assertEquals(false, marked)
        attempt()
        assertEquals(true, marked)
        attempt()
        assertEquals(2, attempts)
    }

    @Test fun `any other upload failure is still a failure`() {
        assertThrows(IllegalStateException::class.java) {
            runBlocking { uploadOnce(false, refused = { false }, mark = {}) { error("offline") } }
        }
    }
}
