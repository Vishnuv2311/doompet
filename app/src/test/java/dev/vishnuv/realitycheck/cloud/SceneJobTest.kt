package dev.vishnuv.realitycheck.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneJobTest {
    private val doc = mapOf<String, Any?>(
        "status" to "done",
        "description" to "my red car",
        "style" to "CARTOON",
        "frames" to 20L,
        "hasPhoto" to true,
        "framesDone" to 19L,
        "framesTotal" to 19L,
        "revision" to 2L,
        "packPath" to "results/u/j/r2.doompet",
        "createdAt" to 1000L,
        "redo" to mapOf(
            "id" to "r",
            "frames" to listOf(3L, 5L),
            "status" to "running",
            "framesDone" to 1L,
            "error" to "no",
            "refunded" to true,
        ),
    )

    @Test fun `a full document parses, with its redo`() {
        val job = parseSceneJob("j", doc)!!
        assertEquals(20, job.frames)
        assertEquals(19, job.framesTotal)
        assertEquals(2, job.revision)
        assertEquals(true, job.hasPhoto)
        assertEquals("results/u/j/r2.doompet", job.packPath)
        assertEquals(1000L, job.createdAtMillis)
        assertEquals(RedoState("r", listOf(3, 5), "running", 1, "no", true), job.redo)
        assertTrue(job.redo!!.running)
    }

    @Test fun `no status is no job`() {
        assertNull(parseSceneJob("j", doc - "status"))
    }

    @Test fun `what the server hasn't written yet is empty, not an error`() {
        val job = parseSceneJob("j", mapOf("status" to "queued"))!!
        assertNull(job.packPath)
        assertNull(job.redo)
        assertNull(job.error)
        assertEquals(0, job.framesTotal)
        assertTrue(job.running)
    }

    @Test fun `a changed price says the new one`() {
        assertEquals(StartFailure.PriceChanged(3), startFailure("FAILED_PRECONDITION", mapOf("credits" to 3L)))
    }

    // The server uses the same code for "isn't available right now" and "a redo is already running"
    @Test fun `a failed precondition without a price is something else`() {
        assertEquals(StartFailure.Other, startFailure("FAILED_PRECONDITION", null))
    }

    @Test fun `the other refusals are named`() {
        assertEquals(StartFailure.NoCredits, startFailure("RESOURCE_EXHAUSTED", null))
        assertEquals(StartFailure.Paused, startFailure("PERMISSION_DENIED", null))
        assertEquals(StartFailure.SignedOut, startFailure("UNAUTHENTICATED", null))
        assertEquals(StartFailure.Other, startFailure("UNAVAILABLE", null))
        assertEquals(StartFailure.Other, startFailure(null, null))
    }
}
