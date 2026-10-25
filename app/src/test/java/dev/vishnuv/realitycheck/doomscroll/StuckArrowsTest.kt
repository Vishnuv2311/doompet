package dev.vishnuv.realitycheck.doomscroll

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class StuckArrowsTest {

    private val cat = StuckArrowPoints.of(Animal.CAT)

    @Test
    fun `no arrows while nothing was counted`() = assertTrue(stuckArrows(cat, 0).isEmpty())

    @Test
    fun `one arrow per reel`() = assertEquals(37, stuckArrows(cat, 37).size)

    @Test
    fun `a huge count is capped`() = assertEquals(MAX_STUCK_ARROWS, stuckArrows(cat, 1_000).size)

    @Test
    fun `every pet has enough body points`() =
        Animal.entries.forEach { assertTrue(it.name, StuckArrowPoints.of(it).size >= MAX_STUCK_ARROWS) }

    @Test
    fun `arrows sit inside the pet frame`() = Animal.entries.forEach { animal ->
        stuckArrows(StuckArrowPoints.of(animal), MAX_STUCK_ARROWS).forEach {
            assertTrue("$animal $it", it.x in 0f..1f && it.y in 0f..1f)
        }
    }

    // Spread over the body, not bunched in one place, even for a handful of reels
    @Test
    fun `the first few arrows are far apart`() = Animal.entries.forEach { animal ->
        val first = stuckArrows(StuckArrowPoints.of(animal), 5)
        for (i in first.indices) for (j in i + 1 until first.size) {
            assertTrue("$animal $i-$j", hypot(first[i].x - first[j].x, first[i].y - first[j].y) >= 0.1f)
        }
    }

    // Rotation is for an up-pointing tail; past 90° it would stick down into the ground
    @Test
    fun `tails never point into the ground`() = Animal.entries.forEach { animal ->
        stuckArrows(StuckArrowPoints.of(animal), MAX_STUCK_ARROWS).forEach { assertTrue("$animal $it", abs(it.rotation) <= 90f) }
    }

    @Test
    fun `layout is the same every time`() = assertEquals(stuckArrows(cat, 20), stuckArrows(cat, 20))

    // A new reel adds one arrow; the ones already there stay put
    @Test
    fun `more reels keep earlier arrows in place`() = assertEquals(stuckArrows(cat, 10), stuckArrows(cat, 11).take(10))
}
