package dev.vishnuv.realitycheck.ui.builder

import dev.vishnuv.realitycheck.cloud.StartFailure
import java.io.FileNotFoundException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// The builder's problems in the approved words (.agent/errors/site/data.js), never the server's
class BuilderProblemsTest {
    private val modRefusal = "This scene can't be made: the photo or words aren't allowed"

    @Test fun `a failed scene says its credits came back only when they did`() {
        assertEquals(JobFailure("Your scene couldn't be made", "Your credits are back.", refused = false), jobFailure("Something went wrong making the scene", refunded = true))
        assertEquals("Try again.", jobFailure("Something went wrong making the scene", refunded = false).text)
        assertEquals("Your scene couldn't be made", jobFailure(null, refunded = true).head)
    }

    @Test fun `a refused scene asks for other words, never quoting the server`() {
        val refused = jobFailure(modRefusal, refunded = true)
        assertEquals("We can't make this one", refused.head)
        assertEquals("Something in the words or photo isn't allowed. Your credits are back.", refused.text)
        assertTrue(refused.refused)
        assertEquals("Something in the words or photo isn't allowed.", jobFailure(modRefusal, refunded = false).text)
    }

    @Test fun `start failures in the approved words`() {
        fun p(f: StartFailure) = startProblem(f, null, fromListing = false)
        assertEquals(ProblemCopy("You're offline", "Connect, then tap Make again.", ProblemAction.TRY_AGAIN, offline = true), p(StartFailure.Offline))
        assertEquals(ProblemCopy("Our AI is taking a break", "Try again in a few minutes. Nothing was charged.", ProblemAction.TRY_AGAIN), p(StartFailure.Unavailable))
        assertEquals(ProblemCopy(null, "That photo won't open. Pick another.", ProblemAction.PICK_PHOTO), p(StartFailure.PhotoRefused))
        assertEquals(ProblemCopy("Our AI is paused for you", "Too many scenes were refused. Write to us if that's wrong.", ProblemAction.WRITE_TO_US), p(StartFailure.Paused))
        assertEquals(ProblemCopy(null, "Sign in to make scenes.", ProblemAction.SIGN_IN), p(StartFailure.SignedOut))
        assertEquals(ProblemCopy(null, "That scene was deleted.", ProblemAction.OK), p(StartFailure.SceneDeleted))
        assertEquals("It's 1 credit now. Tap Make to go on.", p(StartFailure.PriceChanged(1)).text)
    }

    @Test fun `sign-in and price lines`() {
        assertEquals(ProblemCopy(null, "Couldn't sign in. Try again.", ProblemAction.TRY_AGAIN), signInProblem())
        assertEquals(ProblemCopy(null, "Price didn't load.", ProblemAction.TRY_AGAIN), priceProblem())
    }

    @Test fun `redo refusals are named, not a connection problem`() {
        assertEquals(ProblemCopy(null, "This scene is too old to fix. Make it again instead.", ProblemAction.MAKE_AGAIN), redoStartProblem(StartFailure.TooOld))
        assertEquals(ProblemCopy(null, "A fix is already on its way.", ProblemAction.OK), redoStartProblem(StartFailure.RedoRunning))
        assertEquals(ProblemCopy(null, "It's 3 credits now. Tap Remake to go on.", ProblemAction.REMAKE), redoStartProblem(StartFailure.PriceChanged(3)))
        assertEquals("Couldn't start. Try again.", redoStartProblem(StartFailure.Other).text)
        assertEquals("You're offline", redoStartProblem(StartFailure.Offline).head)
    }

    @Test fun `a failed fix`() {
        assertEquals(ProblemCopy("Those frames couldn't be fixed", "Your credits are back.", ProblemAction.TRY_AGAIN), redoFailure("Something went wrong remaking the frames", refunded = true))
        assertEquals("Something in the note or the new frames isn't allowed.", redoFailure(modRefusal, refunded = false).text)
    }

    @Test fun `every action has a label`() {
        ProblemAction.entries.forEach { assertTrue(it.name, it.label().isNotBlank()) }
        assertEquals("Make it again", ProblemAction.MAKE_AGAIN.label())
        assertEquals("Get credits", ProblemAction.GET_CREDITS.label())
    }

    @Test fun `offline is told by the network's own exceptions, not the code`() {
        // As Functions wraps it: the network's exception is the cause
        assertTrue(isOffline(RuntimeException("INTERNAL", UnknownHostException("x"))))
        assertTrue(isOffline(UnknownHostException("x")))
        assertTrue(isOffline(RuntimeException("DEADLINE_EXCEEDED", SocketTimeoutException("x"))))
        assertTrue(isOffline(ConnectException("x")))
        assertFalse(isOffline(RuntimeException("INTERNAL")))
        assertFalse(isOffline(IllegalStateException("x")))
        // Other IOExceptions aren't the network's: a photo gone, a full disk
        assertFalse(isOffline(FileNotFoundException("gone")))
        assertFalse(isOffline(IOException("No space left on device")))
    }

    @Test fun `a photo that won't read is a photo problem, however deep`() {
        assertTrue(photoUnreadable(FileNotFoundException("gone")))
        assertTrue(photoUnreadable(RuntimeException("upload", FileNotFoundException("gone"))))
        assertFalse(photoUnreadable(UnknownHostException("x")))
    }

    @Test fun `a refused scene is never offered again as it was`() {
        for (fromListing in listOf(false, true)) for (yourAi in listOf(false, true)) {
            val b = failureButtons(refused = true, fromListing = fromListing, yourAi = yourAi)
            assertTrue(b.primary != ProblemAction.MAKE_AGAIN && b.secondary != ProblemAction.MAKE_AGAIN)
        }
        assertEquals(FailureButtons(ProblemAction.CHANGE_WORDS, null), failureButtons(refused = true, fromListing = false, yourAi = true))
        // Make it mine has no words of the person's own: a new photo, or Your AI where it can be reached
        assertEquals(FailureButtons(ProblemAction.PICK_PHOTO, ProblemAction.YOUR_AI), failureButtons(refused = true, fromListing = true, yourAi = true))
        assertEquals(FailureButtons(ProblemAction.PICK_PHOTO, ProblemAction.OK), failureButtons(refused = true, fromListing = true, yourAi = false))
    }

    @Test fun `a technical failure can be made again`() {
        assertEquals(FailureButtons(ProblemAction.MAKE_AGAIN, ProblemAction.CHANGE_WORDS), failureButtons(refused = false, fromListing = false, yourAi = true))
        assertEquals(FailureButtons(ProblemAction.MAKE_AGAIN, null), failureButtons(refused = false, fromListing = true, yourAi = true))
    }

    @Test fun `the fix screen has no sign-in, so signed out is only said`() {
        assertEquals(ProblemCopy(null, "Sign in to make scenes.", ProblemAction.OK), redoStartProblem(StartFailure.SignedOut))
    }
}
