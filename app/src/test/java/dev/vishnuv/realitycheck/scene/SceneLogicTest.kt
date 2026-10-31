package dev.vishnuv.realitycheck.scene

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthTest {
    @Test fun `two images - intact until the limit, final at it`() {
        assertEquals(0, stageFor(count = 0, limit = 10, stages = 2))
        assertEquals(0, stageFor(count = 9, limit = 10, stages = 2))
        assertEquals(1, stageFor(count = 10, limit = 10, stages = 2))
        assertEquals(1, stageFor(count = 50, limit = 10, stages = 2))
    }

    @Test fun `middle stages are spread evenly before the limit`() {
        // 4 images: intact, two middle stages, final
        assertEquals(0, stageFor(count = 2, limit = 9, stages = 4))
        assertEquals(1, stageFor(count = 3, limit = 9, stages = 4))
        assertEquals(2, stageFor(count = 6, limit = 9, stages = 4))
        assertEquals(2, stageFor(count = 8, limit = 9, stages = 4))
        assertEquals(3, stageFor(count = 9, limit = 9, stages = 4))
    }

    @Test fun `a middle stage never shows the final image early`() {
        assertEquals(1, stageFor(count = 99, limit = 100, stages = 3))
    }
}

class VolleyPlannerTest {
    private val planner = VolleyPlanner(maxShots = 3, minGapMs = 2500)

    @Test fun `a hit while idle starts a volley`() {
        assertEquals(VolleyAction.START, planner.onHit(now = 0))
    }

    @Test fun `hits during a volley join it as extra shots`() {
        planner.onHit(now = 0)
        assertEquals(VolleyAction.ADD_SHOT, planner.onHit(now = 100))
        assertEquals(VolleyAction.ADD_SHOT, planner.onHit(now = 200))
    }

    @Test fun `beyond the shot cap a hit only counts, nothing more is drawn`() {
        repeat(3) { planner.onHit(now = 0) }
        assertEquals(VolleyAction.COUNT_ONLY, planner.onHit(now = 100))
    }

    @Test fun `once the gap has passed the next hit starts a new volley`() {
        repeat(3) { planner.onHit(now = 0) }
        planner.onVolleyEnd()
        assertEquals(VolleyAction.START, planner.onHit(now = 2500))
    }

    @Test fun `a hit soon after a volley only counts, so fast scrolling doesn't animate nonstop`() {
        planner.onHit(now = 0)
        planner.onVolleyEnd()
        assertEquals(VolleyAction.COUNT_ONLY, planner.onHit(now = 2499))
    }

    @Test fun `a counted hit doesn't push the next volley back`() {
        planner.onHit(now = 0)
        planner.onVolleyEnd()
        planner.onHit(now = 1000)
        assertEquals(VolleyAction.START, planner.onHit(now = 2500))
    }

    @Test fun `a hit that must play does, even inside the gap`() {
        planner.onHit(now = 0)
        planner.onVolleyEnd()
        assertEquals(VolleyAction.START, planner.onHit(now = 100, always = true))
    }

    @Test fun `while motion is off every hit only counts`() {
        assertEquals(VolleyAction.COUNT_ONLY, planner.onHit(now = 0, animate = false))
        assertEquals(VolleyAction.COUNT_ONLY, planner.onHit(now = 0, animate = false, always = true))
    }
}

class TrajectoryTest {
    private val arc = Arc(fromX = 0f, fromY = 100f, toX = 200f, toY = 100f, apex = 50f)

    @Test fun `the arc starts at the launch point and lands on the target`() {
        assertEquals(0f, arc.x(0f), 0.001f); assertEquals(100f, arc.y(0f), 0.001f)
        assertEquals(200f, arc.x(1f), 0.001f); assertEquals(100f, arc.y(1f), 0.001f)
    }

    @Test fun `the arc rises by the apex height halfway`() {
        assertEquals(100f, arc.x(0.5f), 0.001f)
        assertEquals(50f, arc.y(0.5f), 0.001f)
    }
}

class DecalLayoutTest {
    private val region = Region(0.2f, 0.4f, 0.8f, 0.9f)

    @Test fun `decals land inside the hit region`() {
        decalPoints(seed = 7, count = 24, region = region).forEach { (x, y) ->
            assertTrue(x in 0.2f..0.8f && y in 0.4f..0.9f)
        }
    }

    @Test fun `layout is deterministic, earlier decals never move`() {
        val five = decalPoints(seed = 7, count = 5, region = region)
        assertEquals(five, decalPoints(seed = 7, count = 12, region = region).take(5))
    }

    @Test fun `decal count is capped`() {
        assertEquals(MAX_DECALS, decalPoints(seed = 7, count = 500, region = region).size)
    }
}

class MotionPolicyTest {
    private val policy = MotionPolicy(cooldownMs = 60_000)
    private val calm = PowerState(screenOn = true, powerSave = false, thermal = 0)

    @Test fun `full motion when the phone is calm`() {
        assertEquals(Motion.FULL, policy.motion(calm, now = 0))
    }

    @Test fun `battery saver plays the fewest frames`() {
        assertEquals(Motion.FEWEST, policy.motion(calm.copy(powerSave = true), now = 0))
    }

    @Test fun `screen off stops motion`() {
        assertEquals(Motion.OFF, policy.motion(calm.copy(screenOn = false), now = 0))
    }

    @Test fun `a hot phone stops motion, even in battery saver`() {
        assertEquals(Motion.FULL, policy.motion(calm.copy(thermal = 1), now = 0))
        assertEquals(Motion.OFF, policy.motion(calm.copy(thermal = 2, powerSave = true), now = 0))
    }

    @Test fun `motion stays off for the cooldown after the phone ran hot`() {
        policy.motion(calm.copy(thermal = 2), now = 0)
        assertEquals(Motion.OFF, policy.motion(calm, now = 30_000))
        assertEquals(Motion.OFF, policy.motion(calm.copy(powerSave = true), now = 30_000))
        assertEquals(Motion.FULL, policy.motion(calm, now = 60_000))
    }
}

class LandingTest {
    // A 10x10 image whose art fills rows 6..9 (a rubble pile), nothing above
    private val solidFrom = 6
    private fun column(x: Int, fromY: Int) = IntArray(10 - fromY) { i -> if (fromY + i >= solidFrom) 0xFF000000.toInt() else 0 }

    @Test fun `a point in the air drops onto the art below it`() {
        val (x, y) = landOn(0.5f, 0.3f, width = 10, height = 10, column = ::column)
        assertEquals(0.5f, x, 0.001f)
        assertEquals(0.65f, y, 0.001f)
    }

    @Test fun `a point on the art stays`() {
        assertEquals(0.5f to 0.8f, landOn(0.5f, 0.8f, width = 10, height = 10, column = ::column))
    }

    @Test fun `a point over an empty column stays`() {
        assertEquals(0.5f to 0.3f, landOn(0.5f, 0.3f, width = 10, height = 10) { _, fromY -> IntArray(10 - fromY) })
    }

    @Test fun `faint pixels are not solid`() {
        val haze = 0x20000000
        assertEquals(0.5f to 0.3f, landOn(0.5f, 0.3f, width = 10, height = 10) { _, fromY -> IntArray(10 - fromY) { haze } })
    }
}
