package dev.vishnuv.realitycheck.scene.frames

import org.junit.Assert.assertEquals
import org.junit.Test

class TimingTest {
    @Test fun `the stage follows count over limit`() {
        val s = testScene()
        assertEquals(0, stageFor(s, 0, 10)); assertEquals(0, stageFor(s, 4, 10))
        assertEquals(1, stageFor(s, 5, 10)); assertEquals(1, stageFor(s, 9, 10))
        assertEquals(2, stageFor(s, 10, 10)); assertEquals(2, stageFor(s, 14, 10))
    }

    @Test fun `odd limits pick a stage`() {
        val s = testScene()
        assertEquals(2, stageFor(s, 1, 1)); assertEquals(0, stageFor(s, 0, 1))
        assertEquals(0, stageFor(s, 249, 500)); assertEquals(1, stageFor(s, 250, 500)); assertEquals(2, stageFor(s, 500, 500))
        assertEquals(2, stageFor(s, 3, 0))
        val third = s.copy(stages = listOf(Stage(0f, "idle0"), Stage(0.333f, "idle1"), Stage(1f, "dead")))
        assertEquals(1, stageFor(third, 1, 3))
    }

    @Test fun `a clip plays its entries at its fps`() {
        val hit = Clip(listOf(2, 2, 3), 10f)
        assertEquals(300L, clipMs(hit))
        assertEquals(2, clipFrame(hit, 0, loop = false)); assertEquals(3, clipFrame(hit, 250, loop = false))
        assertEquals(3, clipFrame(hit, 5000, loop = false))
        assertEquals(2, clipFrame(hit, 300, loop = true))
    }

    @Test fun `held frames do not count as changes`() {
        assertEquals(200L, msToChange(Clip(listOf(2, 2, 3), 10f), 0, loop = false))
        assertEquals(-1L, msToChange(Clip(listOf(2, 2, 3), 10f), 250, loop = false))
        assertEquals(400L, msToChange(Clip(listOf(0, 0, 0, 0, 1), 10f), 0, loop = true))
        assertEquals(100L, msToChange(Clip(listOf(0, 0, 0, 0, 1), 10f), 400, loop = true))
        assertEquals(-1L, msToChange(Clip(listOf(4), 1f), 0, loop = true))
    }
}
