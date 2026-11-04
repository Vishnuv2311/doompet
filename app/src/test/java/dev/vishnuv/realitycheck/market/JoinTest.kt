package dev.vishnuv.realitycheck.market

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JoinTest {
    @Test
    fun `joining starts at the first step the account still needs`() {
        assertEquals(JoinStep.SIGN_IN, firstJoinStep(signedIn = false, handle = null, changing = false, termsAccepted = false))
        assertEquals(JoinStep.SIGN_IN, firstJoinStep(signedIn = false, handle = "moth", changing = true, termsAccepted = true))
        assertEquals(JoinStep.HANDLE, firstJoinStep(signedIn = true, handle = null, changing = false, termsAccepted = false))
        assertEquals(JoinStep.RULES, firstJoinStep(signedIn = true, handle = "moth", changing = false, termsAccepted = false))
        assertNull(firstJoinStep(signedIn = true, handle = "moth", changing = false, termsAccepted = true))
    }

    @Test
    fun `changing the handle always asks for it`() {
        assertEquals(JoinStep.HANDLE, firstJoinStep(signedIn = true, handle = "moth", changing = true, termsAccepted = true))
        assertEquals(JoinStep.HANDLE, firstJoinStep(signedIn = true, handle = "moth", changing = true, termsAccepted = false))
    }

    @Test
    fun `after the handle come the rules only when not accepted yet`() {
        assertEquals(JoinStep.RULES, afterHandle(termsAccepted = false))
        assertNull(afterHandle(termsAccepted = true))
    }

    @Test
    fun `rules are loaded whenever the rules step is on screen without them`() {
        // Every way into the rules: first step, after the handle, after a sign-in, a terms change
        assertEquals(JoinStep.RULES, firstJoinStep(signedIn = true, handle = "moth", changing = false, termsAccepted = false))
        assertEquals(JoinStep.RULES, afterHandle(termsAccepted = false))
        assertTrue(rulesLoadNeeded(JoinStep.RULES, ""))
        assertTrue(rulesLoadNeeded(JoinStep.RULES, "  \n"))
        assertFalse(rulesLoadNeeded(JoinStep.RULES, "The rules"))
        assertFalse(rulesLoadNeeded(JoinStep.HANDLE, ""))
        assertFalse(rulesLoadNeeded(null, ""))
    }

    @Test
    fun `agreeing needs the rules text`() {
        assertFalse(canAgree(rules = "", agreed = true, busy = false))
        assertFalse(canAgree(rules = "  ", agreed = true, busy = false))
        assertFalse(canAgree(rules = "The rules", agreed = false, busy = false))
        assertFalse(canAgree(rules = "The rules", agreed = true, busy = true))
        assertTrue(canAgree(rules = "The rules", agreed = true, busy = false))
    }

    @Test
    fun `the handle step says change only when there is a handle`() {
        assertEquals("Pick a handle", handleHeading(hasHandle = false))
        assertEquals("Change your handle", handleHeading(hasHandle = true))
    }

    @Test
    fun `terms are accepted at the current version or later`() {
        assertFalse(termsAccepted(accepted = null, current = 0))
        assertFalse(termsAccepted(accepted = 1, current = 2))
        assertTrue(termsAccepted(accepted = 2, current = 2))
        assertTrue(termsAccepted(accepted = 3, current = 2))
    }

    @Test
    fun `a refused handle or terms change is told apart`() {
        assertEquals(JoinProblem.TAKEN, joinProblem("ALREADY_EXISTS"))
        assertEquals(JoinProblem.NOT_ALLOWED, joinProblem("INVALID_ARGUMENT"))
        assertEquals(JoinProblem.TERMS_CHANGED, joinProblem("FAILED_PRECONDITION"))
        assertEquals(JoinProblem.OTHER, joinProblem("INTERNAL"))
        assertEquals(JoinProblem.OTHER, joinProblem(null))
    }
}
