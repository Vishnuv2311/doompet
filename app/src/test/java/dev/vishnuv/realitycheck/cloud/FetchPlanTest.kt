package dev.vishnuv.realitycheck.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FetchPlanTest {
    private fun job(status: String = "done", revision: Int = 1, packPath: String? = "p", createdAt: Long = 0, redo: RedoState? = null) =
        SceneJob("j", status, "", "CARTOON", 10, false, 0, 10, revision, packPath, null, false, createdAt, redo)

    @Test fun `nothing to fetch until the job is done with a pack`() {
        assertEquals(FetchPlan.Skip, fetchPlan(job(status = "running"), 0, null))
        assertEquals(FetchPlan.Skip, fetchPlan(job(packPath = null), 0, null))
    }

    @Test fun `a first result installs`() {
        assertEquals(FetchPlan.Install, fetchPlan(job(), 0, null))
    }

    @Test fun `a new revision replaces its scene`() {
        assertEquals(FetchPlan.Replace("local"), fetchPlan(job(revision = 2), 1, "local"))
    }

    @Test fun `a revision already fetched is left alone`() {
        assertEquals(FetchPlan.Skip, fetchPlan(job(revision = 2), 2, "local"))
    }

    @Test fun `a scene deleted while its redo ran doesn't come back`() {
        assertEquals(FetchPlan.Skip, fetchPlan(job(revision = 2), 1, null))
    }

    @Test fun `a job dropped with its deleted scene is never fetched`() {
        assertEquals(FetchPlan.Skip, fetchPlan(job(revision = 1), 0, null, dropped = true))
        assertEquals(FetchPlan.Skip, fetchPlan(job(revision = 1), 0, "old", dropped = true))
    }

    @Test fun `a whole remake replaces the scene it was started from`() {
        assertEquals(FetchPlan.Replace("old"), fetchPlan(job(), 0, "old"))
    }

    @Test fun `a redo that finished while the screen was closed is fetched on opening`() {
        assertTrue(redoArrived(null, job(revision = 2), FetchPlan.Replace("local")))
    }

    @Test fun `opening on a scene that's up to date fetches nothing`() {
        assertFalse(redoArrived(null, job(revision = 2), FetchPlan.Skip))
    }

    // The worker can win the fetch; the open screen still has to show the new frames
    @Test fun `a new revision the worker already fetched still counts`() {
        assertTrue(redoArrived(1, job(revision = 2), FetchPlan.Skip))
        assertFalse(redoArrived(2, job(revision = 2), FetchPlan.Skip))
    }

    private val day = 24 * 3600_000L

    @Test fun `a finished scene of ours can be fixed for 30 days`() {
        assertTrue(canRedo(job(), "local", 30 * day - 1))
        assertFalse(canRedo(job(), "local", 30 * day))
    }

    @Test fun `someone else's copy can't be fixed`() {
        assertFalse(canRedo(job(), null, 1))
        assertFalse(canRedo(null, "local", 1))
    }

    @Test fun `a scene still being made or fixed can't be fixed`() {
        assertFalse(canRedo(job(status = "running"), "local", 1))
        assertFalse(canRedo(job(redo = RedoState("r", listOf(1), "queued", 0, null, false)), "local", 1))
        assertTrue(canRedo(job(redo = RedoState("r", listOf(1), "done", 1, null, false)), "local", 1))
    }
}
