package dev.vishnuv.realitycheck.cloud

import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class AccountDeletionTest {
    private class Steps(val failServer: Throwable? = null, val failForget: Boolean = false) : DeleteSteps {
        val calls = mutableListOf<String>()
        override suspend fun callServer() { calls += "server"; failServer?.let { throw it } }
        override suspend fun forgetLocal() { calls += "forget"; if (failForget) error("disk") }
        override suspend fun signOut() { calls += "signOut" }
    }

    @Test fun deletesThenForgetsThenSignsOut() = runTest {
        val s = Steps()
        assertEquals(DeleteState.Done, runDeletion(s))
        assertEquals(listOf("server", "forget", "signOut"), s.calls)
    }

    @Test fun serverFailureStaysSignedIn() = runTest {
        val s = Steps(failServer = IllegalStateException("offline"))
        assertEquals(DeleteState.Failed(DELETE_FAILED), runDeletion(s))
        assertEquals(listOf("server"), s.calls)
    }

    @Test fun localFailureStillSignsOut() = runTest {
        val s = Steps(failForget = true)
        assertEquals(DeleteState.Done, runDeletion(s))
        assertEquals(listOf("server", "forget", "signOut"), s.calls)
    }

    // No kotlin-test here, so assertFailsWith by hand
    @Test fun cancellingIsNotAFailure() = runTest {
        try {
            runDeletion(Steps(failServer = CancellationException()))
            fail("Expected a CancellationException")
        } catch (_: CancellationException) {
        }
    }

    @Test fun linesNameWhatIsLost() = assertEquals(
        listOf(
            "Your 9 credits go, and don't come back.",
            "The server's copies of your Our AI scenes are deleted, and a scene still being made stops.",
            "You're signed out.",
            "Scenes on this phone stay, but can't be fixed any more.",
        ),
        deleteAccountLines(9),
    )

    @Test fun linesForOneOrUnknownCredits() {
        assertEquals("Your 1 credit goes, and doesn't come back.", deleteAccountLines(1).first())
        assertEquals("Unused credits go, and don't come back.", deleteAccountLines(0).first())
        assertEquals("Unused credits go, and don't come back.", deleteAccountLines(null).first())
    }
}
