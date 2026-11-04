package dev.vishnuv.realitycheck.market

import dev.vishnuv.realitycheck.cloud.KeyValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubmissionsTest {
    @Test
    fun `no record on the server reuses the id for the same pack`() {
        assertTrue(reuseSubmission(null, sameRevision = true))
    }

    @Test
    fun `a submission still going reuses the id for the same pack`() {
        for (status in listOf("checking", "waiting", "approved")) assertTrue(status, reuseSubmission(status, sameRevision = true))
    }

    @Test
    fun `a redone pack always gets a new id`() {
        for (status in listOf(null, "checking", "waiting", "approved", "live", "refused")) {
            assertFalse("for $status", reuseSubmission(status, sameRevision = false))
        }
    }

    @Test
    fun `an ended or live submission starts again`() {
        for (status in listOf("live", "refused", "removed", "withdrawn", "something new")) {
            assertFalse(status, reuseSubmission(status, sameRevision = true))
        }
    }

    @Test
    fun `retries wait 2 s, 5 s, then longer up to 30 s`() {
        assertEquals(listOf(2_000L, 5_000L, 10_000L, 20_000L, 30_000L, 30_000L), (0..5).map(::submissionRetryMs))
        assertEquals(30_000L, submissionRetryMs(1000))
        assertEquals(2_000L, submissionRetryMs(-1))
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
    fun `a submission is remembered with the revision submitted`() {
        links.recordSubmission("local", "sub-1", 3)
        assertEquals("sub-1", links.submissionFor("local"))
        assertEquals(3, links.submittedRevision("local"))
    }

    @Test
    fun `an older record without a revision still reads`() {
        values.put("ms:local", "sub-0")
        assertEquals("sub-0", links.submissionFor("local"))
        assertNull(links.submittedRevision("local"))
        links.recordSubmission("local", "sub-2")
        assertEquals("sub-2", links.submissionFor("local"))
        assertNull(links.submittedRevision("local"))
    }
}
