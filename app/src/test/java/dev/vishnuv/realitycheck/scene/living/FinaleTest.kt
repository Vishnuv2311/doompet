package dev.vishnuv.realitycheck.scene.living

import dev.vishnuv.realitycheck.scene.Region
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FinaleTest {
    private val bounds = Region(0.2f, 0.1f, 0.8f, 0.9f)

    @Test fun `an upright victim falls onto its side and rests on the ground`() {
        val pose = finalePose(Ending.TIP_OVER, 1f, madeFinalImage = false, aspect = 1f, side = 1, bounds = bounds)
        assertEquals(-90f, pose.rotation, 1e-3f)
        // centre 0.5, half width 0.3: the rotated body's lowest point lands on the ground at 0.9
        assertEquals(0.9f - 0.5f - 0.3f, pose.dy, 1e-3f)
    }

    @Test fun `a lying victim goes limp instead of standing on end`() {
        val pose = finalePose(Ending.TIP_OVER, 1f, madeFinalImage = false, aspect = 1.3f, side = 1, bounds = bounds)
        assertEquals(0f, pose.rotation, 1e-3f)
        assertEquals(6f, abs(pose.baseRotation), 1e-3f)
        assertTrue(pose.scaleY < 0.8f)
    }

    @Test fun `a slump leans 22 degrees when upright`() {
        assertEquals(22f, abs(finalePose(Ending.SLUMP, 1f, false, 1f, -1, bounds).baseRotation), 1e-3f)
    }

    @Test fun `with a made final image the body only gives way`() {
        for (kind in listOf(Ending.TIP_OVER, Ending.SLUMP, Ending.FLIP, Ending.FLATTEN)) {
            val pose = finalePose(kind, 1f, madeFinalImage = true, aspect = 1f, side = 1, bounds = bounds)
            assertEquals(kind.name, 0f, pose.rotation, 1e-3f)
            assertEquals(kind.name, 0f, pose.baseRotation, 1e-3f)
            assertEquals(kind.name, 1f, pose.scaleX, 0.02f)
            assertEquals(kind.name, 1f, pose.scaleY, 0.02f)
        }
    }

    @Test fun `pop and bury keep their own motion with a made final image`() {
        assertTrue(finalePose(Ending.POP, 0.3f, madeFinalImage = true, aspect = 1f, side = 1, bounds = bounds).scaleX > 1f)
        assertEquals(1f, finalePose(Ending.BURY, 0.5f, madeFinalImage = true, aspect = 1f, side = 1, bounds = bounds).scaleY, 1e-3f)
    }

    @Test fun `durations match the lab`() {
        val ms = Ending.entries.associateWith(::finaleMs)
        assertEquals(mapOf(
            Ending.COLLAPSE to 800L, Ending.FLIP to 700L, Ending.TIP_OVER to 650L, Ending.SLUMP to 900L,
            Ending.FLATTEN to 1000L, Ending.POP to 600L, Ending.BURY to 300L,
        ), ms)
    }

    @Test fun `past the end the pose stays at the end`() {
        for (kind in Ending.entries) for (made in listOf(true, false)) {
            assertEquals(kind.name, finalePose(kind, 1f, made, 1f, 1, bounds), finalePose(kind, 5f, made, 1f, 1, bounds))
            assertEquals(kind.name, finalePose(kind, 0f, made, 1f, 1, bounds), finalePose(kind, -2f, made, 1f, 1, bounds))
        }
    }
}
