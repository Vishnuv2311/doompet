package dev.vishnuv.realitycheck.scene.frames

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class FramesShownTest {
    // The test scene's clips: idle0 0,1; hit0 2,2,3; idle1 4; hit1 5; death 6,7; dead 8; hand 9,9,9,9; stone 10,11
    private fun weighted(vararg w: Int) = testScene().copy(weights = w.toList())

    private fun SceneFile.keptSet(n: Int) = keptFrames(n).withIndex().filter { it.value }.map { it.index }.toSet()

    @Test fun `a file without weights counts every frame as 100`() {
        val s = testScene()
        assertEquals(100, s.weight(3))
        assertEquals(12, s.shownFrames())
        // Each clip's first entry is its top frame: 0, 2, 4, 5, 6, 8, 9, 10
        assertEquals(8, s.fewestFrames())
        assertEquals(setOf(0, 2, 4, 5, 6, 8, 9, 10), s.keptSet(8))
    }

    @Test fun `fewer frames keep the highest weights, ties to the earlier frame`() {
        val s = weighted(100, 10, 100, 40, 100, 100, 100, 30, 100, 100, 100, 20)
        assertEquals(8, s.fewestFrames())
        assertEquals(setOf(0, 2, 4, 5, 6, 8, 9, 10, 3), s.keptSet(9))
        assertEquals(setOf(0, 2, 4, 5, 6, 8, 9, 10, 3, 7), s.keptSet(10))
        val tied = weighted(100, 50, 100, 50, 100, 100, 100, 50, 100, 100, 100, 50)
        assertEquals(setOf(0, 2, 4, 5, 6, 8, 9, 10, 1), tied.keptSet(9))
    }

    @Test fun `each clip keeps its highest-weight frame, ties to the clip's earlier entry`() {
        // hit0 2,2,3: 3 outweighs 2; death 6,7: tied, so 6
        val s = weighted(100, 10, 30, 90, 100, 100, 80, 80, 100, 100, 100, 20)
        assertEquals(setOf(0, 3, 4, 5, 6, 8, 9, 10), s.keptSet(1))
        assertEquals(8, s.fewestFrames())
    }

    @Test fun `a skipped frame's time goes to the kept frame before it`() {
        val s = weighted(100, 10, 100, 40, 100, 100, 100, 30, 100, 100, 100, 20).showing(8)
        assertEquals(listOf(0, 0), s.clips.getValue("idle0").frames)
        assertEquals(listOf(2, 2, 2), s.clips.getValue("hit0").frames)
        assertEquals(listOf(10, 10), s.clips.getValue("stone").frames)
        assertEquals(10f, s.clips.getValue("hit0").fps)
    }

    @Test fun `a clip whose first entries are skipped starts on its first kept frame`() {
        val s = weighted(100, 10, 30, 90, 100, 100, 100, 30, 100, 100, 100, 20).showing(8)
        assertEquals(listOf(3, 3, 3), s.clips.getValue("hit0").frames)
    }

    @Test fun `showing every frame or more leaves the scene as it is`() {
        val s = weighted(100, 10, 100, 40, 100, 100, 100, 30, 100, 100, 100, 20)
        assertSame(s, s.showing(12))
        assertSame(s, s.showing(500))
    }

    @Test fun `asking for fewer than the fewest shows the fewest`() {
        val s = weighted(100, 10, 100, 40, 100, 100, 100, 30, 100, 100, 100, 20)
        assertEquals(s.showing(8), s.showing(1))
        assertEquals(s.showing(8), s.showing(-3))
    }

    @Test fun `frames no clip uses are not counted`() {
        val s = testScene().let { it.copy(frames = it.frames + "spare.webp") }
        assertEquals(12, s.shownFrames())
        assertEquals(false, s.keptFrames(13)[12])
    }

    @Test fun `the fewest of a reduced scene is the fewest of the original`() {
        val s = weighted(100, 10, 100, 40, 100, 100, 100, 30, 100, 100, 100, 20)
        assertEquals(s.showing(8), s.showing(10).showing(s.showing(10).fewestFrames()))
    }

    @Test fun `a clip shown as one frame no longer redraws`() {
        val s = weighted(100, 10, 100, 40, 100, 100, 100, 30, 100, 100, 100, 20)
        val geo = Geometry(400f, 900f, 20f, 460f, 160f, 2f)
        val full = FramePlayer(s, geo, 3).also { it.start(0, 10, 0); it.step(0) }
        val fewest = FramePlayer(s.showing(8), geo, 3).also { it.start(0, 10, 0); it.step(0) }
        assertEquals(500L, full.frameDelayMs(0))
        assertEquals(0L, fewest.frameDelayMs(0))
    }
}
