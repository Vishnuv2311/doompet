package dev.vishnuv.realitycheck.market

import dev.vishnuv.realitycheck.cloud.KeyValues
import dev.vishnuv.realitycheck.cloud.SubmissionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import dev.vishnuv.realitycheck.util.english
import org.junit.Test
import kotlinx.coroutines.test.runTest

class SubmitCopyTest {
    private fun state(status: String, reason: String? = null, listingId: String? = null) = SubmissionState(status, reason, listingId)

    @Test
    fun `each submission status has its line`() {
        assertEquals("Checking", submitStatusText(state("checking")))
        assertEquals("Waiting for review", submitStatusText(state("waiting")))
        assertEquals("Waiting for review", submitStatusText(state("approved")))
        assertEquals("In the market", submitStatusText(state("live", listingId = "l1")))
        assertEquals("Taken out", submitStatusText(state("removed")))
    }

    @Test
    fun `withdrawn, unknown and missing submissions have no line`() {
        assertNull(submitStatusText(state("withdrawn")))
        assertNull(submitStatusText(state("something-new")))
        assertNull(submitStatusText(null))
    }

    @Test
    fun `a copy is refused with its reason`() {
        assertEquals("Not accepted: it copies someone else's scene.", submitStatusText(state("refused", "copied")))
    }

    @Test
    fun `every refusal reason has its own line`() {
        val reasons = listOf("real_person_no_consent", "sexual", "violent", "hate", "broken", "other")
        val lines = reasons.map { submitStatusText(state("refused", it))!! }
        lines.forEach { assertTrue(it, it.startsWith("Not accepted: ")) }
        assertEquals(reasons.size, lines.toSet().size)
    }

    @Test
    fun `a refusal without a known reason still says it was not accepted`() {
        assertEquals("Not accepted", submitStatusText(state("refused")))
        assertEquals("Not accepted", submitStatusText(state("refused", "a-reason-we-do-not-know")))
    }

    private val values = object : KeyValues {
        val map = HashMap<String, Any>()
        override fun get(key: String) = map[key]
        override fun put(key: String, value: Any) { map[key] = value }
        override fun remove(key: String) { map.remove(key) }
        override fun keys() = map.keys.toSet()
    }
    private val links = MarketLinks(values)

    @Test
    fun `a scene that came from the market can't be submitted`() {
        links.recordInstall("local1", "listing-1", 1)
        assertFalse(canSubmit("local1", links))
    }

    @Test
    fun `a scene made here or imported can be submitted`() {
        assertTrue(canSubmit("local2", links))
        links.recordMadeHere("local2")
        assertTrue(canSubmit("local2", links))
    }

    @Test
    fun `made with is Our AI when there is a job, Your AI when made here, else other`() {
        assertEquals(MadeWith.OUR_AI, madeWithFor(hasJob = true, madeHere = false))
        assertEquals(MadeWith.OUR_AI, madeWithFor(hasJob = true, madeHere = true))
        assertEquals(MadeWith.YOUR_AI, madeWithFor(hasJob = false, madeHere = true))
        assertEquals(MadeWith.OTHER, madeWithFor(hasJob = false, madeHere = false))
        assertEquals("our_ai", MadeWith.OUR_AI.wire)
        assertEquals("your_ai", MadeWith.YOUR_AI.wire)
        assertEquals("other", MadeWith.OTHER.wire)
    }

    @Test
    fun `a new revision replaces the scene's live listing`() {
        assertEquals("l1", replacesFor("l1"))
        assertNull(replacesFor(null))
        assertNull(replacesFor(""))
    }

    @Test
    fun `take-out stays while a new revision waits`() {
        var live: String? = liveListingAfter(null, state("live", listingId = "l1"))
        assertTrue(showTakeOut(live))
        // The second submission is checked, then waits for review: the first listing is still live
        live = liveListingAfter(live, state("checking"))
        assertTrue(showTakeOut(live))
        live = liveListingAfter(live, state("waiting"))
        assertTrue(showTakeOut(live))
        assertEquals("l1", live)
    }

    @Test
    fun `after a refusal the next submit still replaces the live listing`() {
        var live: String? = liveListingAfter(null, state("live", listingId = "l1"))
        live = liveListingAfter(live, state("refused", "copied", listingId = null))
        assertEquals("l1", replacesFor(live))
        assertTrue(showTakeOut(live))
        // An unreadable status changes nothing either
        assertEquals("l1", liveListingAfter(live, null))
    }

    @Test
    fun `a withdrawn or removed listing is no longer live`() {
        assertNull(liveListingAfter("l1", state("withdrawn", listingId = "l1")))
        assertNull(liveListingAfter("l1", state("removed", listingId = "l1")))
        // Another listing's end leaves this one
        assertEquals("l1", liveListingAfter("l1", state("removed", listingId = "l2")))
        assertFalse(showTakeOut(null))
    }

    @Test
    fun `a newer live submission moves the live listing`() {
        assertEquals("l2", liveListingAfter("l1", state("live", listingId = "l2")))
        assertEquals("l1", liveListingAfter("l1", state("live", listingId = null)))
    }

    @Test
    fun `send waits for the status and for nothing in progress`() {
        assertFalse(canSend(statusLoaded = false, status = null, sending = false))
        assertTrue(canSend(statusLoaded = true, status = null, sending = false))
        assertTrue(canSend(statusLoaded = true, status = "live", sending = false))
        assertTrue(canSend(statusLoaded = true, status = "refused", sending = false))
        assertFalse(canSend(statusLoaded = true, status = "checking", sending = false))
        assertFalse(canSend(statusLoaded = true, status = "waiting", sending = false))
        assertFalse(canSend(statusLoaded = true, status = "approved", sending = false))
        assertFalse(canSend(statusLoaded = true, status = null, sending = true))
    }

    @Test
    fun `name and idea within their limits`() {
        assertTrue(submitFieldsOk("Moth", ""))
        assertTrue(submitFieldsOk("a".repeat(40), "b".repeat(500)))
        assertTrue(submitFieldsOk("  Moth  ", "idea"))
        assertFalse(submitFieldsOk("   ", "idea"))
        assertFalse(submitFieldsOk("a".repeat(41), ""))
        assertFalse(submitFieldsOk("Moth", "b".repeat(501)))
    }

    @Test
    fun `the handle hint is shown only for a handle that can't be used`() {
        assertNull(handleHint(""))
        assertNull(handleHint("Moth.Ball_2"))
        assertNull(handleHint("abc"))
        assertEquals(HANDLE_RULE, handleHint("ab"))
        assertEquals(HANDLE_RULE, handleHint("has space"))
        assertEquals(HANDLE_RULE, handleHint("a".repeat(21)))
    }

    // The server's words, as functions/src/market.ts throws them, with their codes
    private fun refused(code: String, message: String) = submitProblem(MarketError.Refused, code, message)

    @Test
    fun `each refusal of submitScene the app knows is read by its code and words`() {
        assertEquals(SubmitProblem.WAITING, refused("RESOURCE_EXHAUSTED", "Too many scenes are waiting"))
        assertEquals(SubmitProblem.TODAY, refused("RESOURCE_EXHAUSTED", "Too many scenes today"))
        assertEquals(SubmitProblem.NAME, refused("INVALID_ARGUMENT", "Name it in up to 40 characters"))
        assertEquals(SubmitProblem.IDEA, refused("INVALID_ARGUMENT", "The idea is up to 500 characters"))
        assertEquals(SubmitProblem.NO_HANDLE, refused("FAILED_PRECONDITION", "Pick a handle first"))
        assertEquals(SubmitProblem.TERMS, refused("FAILED_PRECONDITION", "Accept the terms first"))
    }

    @Test
    fun `any other refusal is a plain could not send, whatever the server said`() {
        listOf(
            "INVALID_ARGUMENT" to "Bad submission id",
            "INVALID_ARGUMENT" to "Bad style",
            "FAILED_PRECONDITION" to "Upload the scene first",
            "FAILED_PRECONDITION" to "The upload isn't ready",
            "FAILED_PRECONDITION" to "That scene can't be replaced",
            "PERMISSION_DENIED" to "Not your scene",
            // The right words under another code are not that refusal
            "INVALID_ARGUMENT" to "Too many scenes today",
            "RESOURCE_EXHAUSTED" to "Something new",
        ).forEach { (code, message) -> assertEquals(message, SubmitProblem.OTHER, refused(code, message)) }
        assertEquals(SubmitProblem.OTHER, submitProblem(MarketError.Refused, null, null))
        assertEquals(SubmitProblem.OTHER, submitProblem(MarketError.Gone, "NOT_FOUND", "That scene isn't in the market"))
    }

    @Test
    fun `no network, signed out and too big are read from the error alone`() {
        assertEquals(SubmitProblem.OFFLINE, submitProblem(MarketError.Offline, null, "timeout"))
        assertEquals(SubmitProblem.SIGNED_OUT, submitProblem(MarketError.SignedOut, "UNAUTHENTICATED", "Sign in first"))
        assertEquals(SubmitProblem.TOO_BIG, submitProblem(MarketError.Broken, null, "pack too large"))
    }

    @Test
    fun `a failed submit says why in the app's own words`() {
        assertEquals("Connect, then try again.", english(submitProblemText(SubmitProblem.OFFLINE)))
        assertEquals("Sign in to share a scene.", english(submitProblemText(SubmitProblem.SIGNED_OUT)))
        assertEquals("Pick a handle first.", english(submitProblemText(SubmitProblem.NO_HANDLE)))
        assertEquals("Agree to the market rules first.", english(submitProblemText(SubmitProblem.TERMS)))
        assertEquals("Keep the name under 40 letters.", english(submitProblemText(SubmitProblem.NAME)))
        assertEquals("Keep the idea under 500 letters.", english(submitProblemText(SubmitProblem.IDEA)))
        assertEquals("This scene is too big to share.", english(submitProblemText(SubmitProblem.TOO_BIG)))
        assertEquals("Couldn't send it. Try again.", english(submitProblemText(SubmitProblem.OTHER)))
    }

    @Test
    fun `a limit's line says the market's own number`() {
        assertEquals(
            "3 of your scenes are waiting for review. Share more once one is done.",
            english(submitProblemText(SubmitProblem.WAITING)),
        )
        assertEquals("That's 10 scenes today. Share more tomorrow.", english(submitProblemText(SubmitProblem.TODAY)))
        assertEquals(
            "5 of your scenes are waiting for review. Share more once one is done.",
            english(submitProblemText(SubmitProblem.WAITING, maxWaiting = 5)),
        )
        assertEquals("That's 1 scene today. Share more tomorrow.", english(submitProblemText(SubmitProblem.TODAY, maxPerDay = 1)))
    }

    @Test
    fun `a refusal's note shows the server's own words as fixed copy and a reviewer's as written`() {
        fun refused(note: String?) = SubmissionState("refused", "other", null, note)
        assertEquals("Your scene didn't arrive. Send it again.", refusalNoteText(refused("The upload changed")))
        assertEquals("Your scene didn't arrive. Send it again.", refusalNoteText(refused("The upload is missing")))
        assertEquals("We couldn't finish checking it. Send it again.", refusalNoteText(refused("The check didn't finish")))
        assertEquals("A newer version of this scene was published.", refusalNoteText(refused("A newer version of this scene was published.")))
        assertEquals("The scene it replaces isn't in the market any more.", refusalNoteText(refused("The scene it replaces isn't in the market any more.")))
        assertEquals("Part of the scene is damaged.", refusalNoteText(refused("A file in the scene couldn't be read.")))
        assertEquals("One picture is damaged.", refusalNoteText(refused("A picture can't be decoded")))
        assertEquals("Most of the pictures are already in the market.", refusalNoteText(refused("Most of the pictures are already in the market")))
        assertEquals("The cat's face is cut off.", refusalNoteText(refused("  The cat's face is cut off.  ")))
        assertNull(refusalNoteText(refused(null)))
        assertNull(refusalNoteText(refused("   ")))
        // Only a refusal has a note to show
        assertNull(refusalNoteText(SubmissionState("live", null, "l1", "Nice one")))
        assertNull(refusalNoteText(null))
    }

    @Test
    fun `a failure's line counts only while its attempt is the latest`() {
        val attempts = Attempts()
        val send = attempts.next()
        assertTrue(attempts.isLatest(send))
        // A send, then (while its limit's line waits on config) the line is cleared and a new send starts
        val cleared = attempts.next()
        val again = attempts.next()
        assertFalse(attempts.isLatest(send))
        assertFalse(attempts.isLatest(cleared))
        assertTrue(attempts.isLatest(again))
        // Each attempt is new, never one used before
        assertTrue(again > cleared && cleared > send)
    }

    @Test
    fun `only a note that sending again fixes asks for Send again`() {
        fun refused(note: String?) = SubmissionState("refused", "broken", null, note)
        assertTrue(refusalSaysResend(refused("The upload is missing")))
        assertTrue(refusalSaysResend(refused("The upload changed")))
        assertTrue(refusalSaysResend(refused("The check didn't finish")))
        assertFalse(refusalSaysResend(refused("A picture can't be decoded")))
        assertFalse(refusalSaysResend(refused("Send it again, please")))
        assertFalse(refusalSaysResend(refused(null)))
        assertFalse(refusalSaysResend(SubmissionState("live", null, "l1", "The upload is missing")))
        assertFalse(refusalSaysResend(null))
    }

    @Test
    fun `a reviewer's note is cut at 300 characters, never inside a character`() {
        assertEquals(300, refusalNoteText(SubmissionState("refused", "other", null, "a".repeat(400)))!!.length)
        val exact = "a".repeat(300)
        assertEquals(exact, refusalNoteText(SubmissionState("refused", "other", null, exact)))
        // An emoji whose first half would be the 300th character is left out whole
        val split = "a".repeat(299) + "😀" + "b"
        assertEquals("a".repeat(299), refusalNoteText(SubmissionState("refused", "other", null, split)))
    }

    @Test
    fun `a delete goes on only once the listing is out of the market or gone`() {
        assertNull(deleteBlockedBy(null))
        assertNull(deleteBlockedBy(MarketError.Gone))
        assertEquals("Connect, then try again.", deleteBlockedBy(MarketError.Offline))
        assertEquals(WITHDRAW_FAILED_COPY, deleteBlockedBy(MarketError.Refused))
        assertEquals(WITHDRAW_FAILED_COPY, deleteBlockedBy(MarketError.SignedOut))
    }

    @Test
    fun `deleting a listed scene takes it out first and stops when that fails`() = runTest {
        val calls = mutableListOf<String>()
        val withdraw: suspend (String) -> Unit = { calls += "withdraw $it" }
        // Listed: out of the market, then deleted
        assertNull(deleteTakingOut("l1", withdraw, { MarketError.Offline }) { calls += "delete" })
        assertEquals(listOf("withdraw l1", "delete"), calls)
        // Not listed: deleted without asking the market
        calls.clear()
        assertNull(deleteTakingOut(null, withdraw, { MarketError.Offline }) { calls += "delete" })
        assertEquals(listOf("delete"), calls)
        // Already gone from the market: deleted
        calls.clear()
        val gone: suspend (String) -> Unit = { throw IllegalStateException("gone") }
        assertNull(deleteTakingOut("l1", gone, { MarketError.Gone }) { calls += "delete" })
        assertEquals(listOf("delete"), calls)
        // Couldn't be taken out: the scene stays and the market's line says why
        calls.clear()
        assertEquals("Connect, then try again.", deleteTakingOut("l1", gone, { MarketError.Offline }) { calls += "delete" })
        assertEquals(WITHDRAW_FAILED_COPY, deleteTakingOut("l1", gone, { MarketError.Refused }) { calls += "delete" })
        assertTrue(calls.isEmpty())
    }

    @Test
    fun `the notice title for each final status`() {
        assertEquals("Your scene is in the market", marketNoticeTitle("live"))
        assertEquals("Your scene wasn't accepted", marketNoticeTitle("refused"))
        assertEquals("Your scene was taken out", marketNoticeTitle("removed"))
        assertNull(marketNoticeTitle("waiting"))
        assertNull(marketNoticeTitle(""))
    }
}
