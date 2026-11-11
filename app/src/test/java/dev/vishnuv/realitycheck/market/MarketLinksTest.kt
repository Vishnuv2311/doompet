package dev.vishnuv.realitycheck.market

import dev.vishnuv.realitycheck.cloud.KeyValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarketLinksTest {
    private val values = object : KeyValues {
        val map = HashMap<String, Any>()
        override fun get(key: String) = map[key]
        override fun put(key: String, value: Any) { map[key] = value }
        override fun remove(key: String) { map.remove(key) }
        override fun keys() = map.keys.toSet()
    }
    private val links = MarketLinks(values)
    private val source = RemixSource("listing-1", "Moth vs Lamp", "moth.ball")

    @Test
    fun `an install is found by listing and revision`() {
        links.recordInstall("local1", "listing-1", 1)
        assertEquals("local1", links.installed("listing-1", 1))
        assertNull(links.installed("listing-1", 2))
        assertNull(links.installed("listing-2", 1))
        assertEquals("listing-1", links.listingFor("local1"))
        assertNull(links.listingFor("local2"))
    }

    @Test
    fun `forget clears everything about a local scene`() {
        links.recordInstall("local1", "listing-1", 1)
        links.recordSubmission("local1", "sub-1")
        links.recordSource("local1", source)
        links.recordMadeHere("local1")
        links.recordInstall("local2", "listing-2", 1)
        links.recordSubmission("local2", "sub-2")
        links.forget("local1")
        assertNull(links.installed("listing-1", 1))
        assertNull(links.listingFor("local1"))
        assertNull(links.submissionFor("local1"))
        assertNull(links.sourceOf("local1"))
        assertFalse(links.madeHere("local1"))
        assertEquals("local2", links.installed("listing-2", 1))
        assertEquals("sub-2", links.submissionFor("local2"))
    }

    @Test
    fun `a live listing is remembered apart from the submission and forgotten with the scene`() {
        assertNull(links.liveListing("local1"))
        links.recordSubmission("local1", "sub-1")
        links.recordLiveListing("local1", "listing-1")
        links.recordLiveListing("local2", "listing-2")
        // A newer submission doesn't touch it
        links.recordSubmission("local1", "sub-2")
        assertEquals("listing-1", links.liveListing("local1"))
        links.clearLiveListing("local1")
        assertNull(links.liveListing("local1"))
        assertEquals("listing-2", links.liveListing("local2"))
        links.recordLiveListing("local1", "listing-1")
        links.forget("local1")
        assertNull(links.liveListing("local1"))
        assertEquals("listing-2", links.liveListing("local2"))
    }

    @Test
    fun `submissions are remembered`() {
        assertNull(links.submissionFor("local1"))
        links.recordSubmission("local1", "sub-1")
        assertEquals("sub-1", links.submissionFor("local1"))
    }

    @Test
    fun `a job source moves to a local id`() {
        links.recordJobSource("job1", source)
        assertEquals(source, links.jobSource("job1"))
        assertNull(links.jobSource("job2"))
        links.recordSource("local1", links.jobSource("job1")!!)
        assertEquals(source, links.sourceOf("local1"))
        assertNull(links.sourceOf("local2"))
    }

    @Test
    fun `moving a job's source to its scene drops the job's entry`() {
        links.recordJobSource("job1", source)
        links.moveJobSource("job1", "local1")
        assertEquals(source, links.sourceOf("local1"))
        assertNull(links.jobSource("job1"))
        assertFalse(values.keys().any { it.startsWith("mj:") })
        // Fetched again (a redo's revision): nothing to move, and the scene keeps its credit
        links.moveJobSource("job1", "local1")
        assertEquals(source, links.sourceOf("local1"))
    }

    @Test
    fun `a job with no source moves nothing`() {
        links.moveJobSource("job2", "local2")
        assertNull(links.sourceOf("local2"))
        assertTrue(values.keys().isEmpty())
    }

    @Test
    fun `a job that never started forgets its source`() {
        links.recordJobSource("job1", source)
        links.forgetJobSource("job1")
        assertNull(links.jobSource("job1"))
        assertTrue(values.keys().isEmpty())
    }

    @Test
    fun `a listing credits its name and handle`() {
        val listing = Listing(
            "listing-1", "Moth vs Lamp", "", dev.vishnuv.realitycheck.ui.builder.KitStyle.CLAY, 10, 1, listOf(0f), listOf("s"), "p", 1,
            "moth.ball", "0123456789abcdef", emptyList(), 0, 0,
        )
        assertEquals(source, listing.asSource())
        assertEquals("Idea from Moth vs Lamp by @moth.ball", source.credit)
    }

    @Test
    fun `a source with line breaks in its words is kept readable`() {
        links.recordSource("local1", RemixSource("l", "Two\nlines", "h.h"))
        assertEquals(RemixSource("l", "Two lines", "h.h"), links.sourceOf("local1"))
    }

    @Test
    fun `a damaged source reads as none`() {
        values.put("mr:local1", "just-one-line")
        values.put("mr:local2", 5)
        assertNull(links.sourceOf("local1"))
        assertNull(links.sourceOf("local2"))
    }

    @Test
    fun `made here is false until recorded`() {
        assertFalse(links.madeHere("local1"))
        links.recordMadeHere("local1")
        assertTrue(links.madeHere("local1"))
        links.forget("local1")
        assertFalse(links.madeHere("local1"))
    }

    @Test
    fun `a submission is found back from its id, revision kept apart`() {
        links.recordSubmission("local1", "sub-1", 3)
        links.recordSubmission("local2", "sub-2")
        assertEquals("local1", links.localIdForSubmission("sub-1"))
        assertEquals("local2", links.localIdForSubmission("sub-2"))
        assertNull(links.localIdForSubmission("sub-3"))
        assertNull(links.localIdForSubmission("sub"))
    }

    private fun recordAccountAndScene() {
        links.recordSubmission("local1", "sub-1", 2)
        links.recordLiveListing("local1", "listing-9")
        links.recordJobSource("job-1", source)
        links.recordInstall("local2", "listing-1", 1)
        links.recordSource("local3", source)
        links.recordMadeHere("local1")
    }

    private fun assertSceneLinksKept() {
        assertEquals("local2", links.installed("listing-1", 1))
        assertEquals("listing-1", links.listingFor("local2"))
        assertEquals(source, links.sourceOf("local3"))
        assertTrue(links.madeHere("local1"))
    }

    private fun assertAccountLinksGone() {
        assertNull(links.submissionFor("local1"))
        assertNull(links.liveListing("local1"))
        assertNull(links.jobSource("job-1"))
    }

    @Test
    fun `another account signing in drops the last one's submissions, live listings and jobs`() {
        links.signedIn("uid-a")
        recordAccountAndScene()
        // The same account again, or a sign-out and back in, keeps them
        links.signedIn("uid-a")
        assertEquals("sub-1", links.submissionFor("local1"))
        assertEquals("listing-9", links.liveListing("local1"))
        links.signedIn("uid-b")
        assertAccountLinksGone()
        assertSceneLinksKept()
    }

    @Test
    fun `the first account seen keeps what was there`() {
        recordAccountAndScene()
        links.signedIn("uid-a")
        assertEquals("sub-1", links.submissionFor("local1"))
        assertEquals("listing-9", links.liveListing("local1"))
    }

    @Test
    fun `a listing counts once`() {
        assertFalse(links.counted("listing-1"))
        links.recordCounted("listing-1")
        assertTrue(links.counted("listing-1"))
        assertFalse(links.counted("listing-2"))
    }

    @Test
    fun `a counted use outlives the scene's delete and the account's links`() {
        links.signedIn("uid-a")
        links.recordInstall("local1", "listing-1", 1)
        links.recordCounted("listing-1")
        links.forget("local1")
        assertNull(links.installed("listing-1", 1))
        assertTrue(links.counted("listing-1"))
        links.forgetAccount()
        assertTrue(links.counted("listing-1"))
    }

    @Test
    fun `a deleted account's links go and the scenes' stay`() {
        links.signedIn("uid-a")
        recordAccountAndScene()
        links.forgetAccount()
        assertAccountLinksGone()
        assertSceneLinksKept()
    }
}
