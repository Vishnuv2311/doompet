package dev.vishnuv.realitycheck.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test fun `a job's method parses, and one with no field was made per frame`() {
        assertEquals(false, parseSceneJob("j", doc + ("ultra" to false))!!.ultra)
        assertEquals(true, parseSceneJob("j", doc + ("ultra" to true))!!.ultra)
        assertEquals(true, parseSceneJob("j", doc)!!.ultra)
    }

    @Test fun `options parse`() {
        val options = parseOurAiOptions(
            mapOf(
                "frameStops" to listOf(10L, 20L),
                "defaultFrames" to 20L,
                "packs" to listOf(mapOf("productId" to "credits_5", "credits" to 5L)),
            ),
        )
        assertEquals(OurAiOptions(listOf(10, 20), 20, listOf(OfferedPack("credits_5", 5))), options)
    }

    @Test fun `bad options are empty, and a bad pack is skipped`() {
        assertEquals(OurAiOptions(emptyList(), null, emptyList()), parseOurAiOptions(emptyMap<String, Any?>()))
        val options = parseOurAiOptions(mapOf("frameStops" to "many", "packs" to listOf(mapOf("productId" to "a"), mapOf("credits" to 3L), "x", mapOf("productId" to "b", "credits" to 2L))))
        assertEquals(OurAiOptions(emptyList(), null, listOf(OfferedPack("b", 2))), options)
    }

    @Test fun missingNewFieldsAreEmpty() {
        val old = parseOurAiOptions(mapOf("frameStops" to listOf(10)))
        assertEquals(0, old.freeFixFrames)
        assertEquals(0, old.freeSceneFrames)
        assertEquals(10, parseOurAiOptions(mapOf("frameStops" to listOf(10), "freeSceneFrames" to 10L)).freeSceneFrames)
        assertEquals(0, parseOurAiOptions(mapOf("frameStops" to listOf(10), "freeSceneFrames" to -3L)).freeSceneFrames)
        assertEquals(emptyMap<Int, IntRange>(), old.waitMinutes)
        val new = parseOurAiOptions(mapOf("frameStops" to listOf(10), "freeFixFrames" to 3, "waitMinutes" to mapOf("20" to listOf(5, 15))))
        assertEquals(3, new.freeFixFrames)
        assertEquals(mapOf(20 to 5..15), new.waitMinutes)
        val job = parseSceneJob("j", doc + ("price" to 3) + ("freeFixUsed" to true))!!
        assertEquals(3, job.price)
        assertEquals(true, job.freeFixUsed)
        val plain = parseSceneJob("j", doc)!!
        assertNull(plain.price)
        assertEquals(false, plain.freeFixUsed)
    }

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

    @Test fun `a listing that can't be remade says so by its reason`() {
        assertEquals(StartFailure.NoIdea, startFailure("FAILED_PRECONDITION", mapOf("reason" to "no_idea")))
        assertEquals(StartFailure.Other, startFailure("FAILED_PRECONDITION", mapOf("reason" to "photo")))
    }

    @Test fun `the other refusals are named`() {
        assertEquals(StartFailure.NoCredits, startFailure("RESOURCE_EXHAUSTED", null))
        assertEquals(StartFailure.Paused, startFailure("PERMISSION_DENIED", null))
        assertEquals(StartFailure.SignedOut, startFailure("UNAUTHENTICATED", null))
        // The function didn't answer, though the phone reached Google
        assertEquals(StartFailure.Unavailable, startFailure("UNAVAILABLE", null))
        assertEquals(StartFailure.Other, startFailure(null, null))
    }

    // The server's words (functions/src/sceneJobs.ts) pick the failure only where it sends no code or detail of its own
    @Test fun `the server's precondition words pick the failure`() {
        assertEquals(StartFailure.Unavailable, startFailure("FAILED_PRECONDITION", null, "Our AI isn't available right now"))
        assertEquals(StartFailure.TooOld, startFailure("FAILED_PRECONDITION", null, "This scene is too old to redo"))
        assertEquals(StartFailure.RedoRunning, startFailure("FAILED_PRECONDITION", null, "A redo is already running"))
        assertEquals(StartFailure.Other, startFailure("FAILED_PRECONDITION", null, "The scene isn't finished"))
        assertEquals(StartFailure.Other, startFailure("FAILED_PRECONDITION", null, "Upload the photo first"))
        // A price or a reason outranks the words
        assertEquals(StartFailure.PriceChanged(4), startFailure("FAILED_PRECONDITION", mapOf("credits" to 4), "The price changed"))
        assertEquals(StartFailure.NoIdea, startFailure("FAILED_PRECONDITION", mapOf("reason" to "no_idea"), "This scene can't be remade"))
    }

    @Test fun `a photo the server won't take and a scene it no longer has`() {
        assertEquals(StartFailure.PhotoRefused, startFailure("INVALID_ARGUMENT", null, "That photo can't be used"))
        assertEquals(StartFailure.Other, startFailure("INVALID_ARGUMENT", null, "Bad frame count"))
        assertEquals(StartFailure.SceneDeleted, startFailure("NOT_FOUND", null, "No such scene"))
        // A listing gone from the market is the builder's to say
        assertEquals(StartFailure.Other, startFailure("NOT_FOUND", null, "This scene isn't in the market any more"))
    }

    @Test fun `a call that never reached the server is offline, whatever its code`() {
        assertEquals(StartFailure.Offline, startFailure("INTERNAL", null, "INTERNAL", offline = true))
        assertEquals(StartFailure.Offline, startFailure("DEADLINE_EXCEEDED", null, offline = true))
        assertEquals(StartFailure.Offline, startFailure(null, null, offline = true))
    }

    @Test fun `a Make it mine job names its listing`() {
        assertEquals("L1", parseSceneJob("j", mapOf("status" to "failed", "fromListing" to "L1"))!!.fromListing)
        assertNull(parseSceneJob("j", mapOf("status" to "failed"))!!.fromListing)
    }

    @Test fun `moderation refusals are told from technical failures`() {
        assertTrue(refusedByModeration("This scene can't be made: the photo or words aren't allowed"))
        assertFalse(refusedByModeration("Something went wrong making the scene"))
        assertFalse(refusedByModeration("Something went wrong remaking the frames"))
        assertFalse(refusedByModeration(null))
    }

    @Test fun `only a certain refusal ends a remake's link`() {
        assertTrue(startRefused("FAILED_PRECONDITION"))
        assertTrue(startRefused("RESOURCE_EXHAUSTED"))
        assertTrue(startRefused("PERMISSION_DENIED"))
        assertFalse(startRefused("UNAVAILABLE"))
        assertFalse(startRefused("DEADLINE_EXCEEDED"))
        assertFalse(startRefused("INTERNAL"))
        assertFalse(startRefused("UNKNOWN"))
        assertFalse(startRefused("CANCELLED"))
        assertFalse(startRefused(null))
    }

    @Test fun `only this account's pack for this job is downloaded`() {
        val job = "0b7c6f1e-3a2d-4c5b-9e8f-112233445566"
        assertTrue(packPathOk("results/u1/$job/r1.doompet", "u1", job))
        assertTrue(packPathOk("results/u1/$job/r12.doompet", "u1", job))
        assertFalse(packPathOk("results/u2/$job/r1.doompet", "u1", job))
        assertFalse(packPathOk("results/u1/other/r1.doompet", "u1", job))
        assertFalse(packPathOk("results/u1/$job/r1.zip", "u1", job))
        assertFalse(packPathOk("results/u1/$job/r.doompet", "u1", job))
        assertFalse(packPathOk("results/u1/$job/r1/../x.doompet", "u1", job))
        assertFalse(packPathOk("market/abc/r1.doompet", "u1", job))
        assertFalse(packPathOk("results/u1/$job/r1.doompet", null, job))
    }
}
