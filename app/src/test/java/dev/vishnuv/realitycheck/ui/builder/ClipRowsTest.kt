package dev.vishnuv.realitycheck.ui.builder

import dev.vishnuv.realitycheck.scene.frames.Clip
import dev.vishnuv.realitycheck.scene.frames.Point
import dev.vishnuv.realitycheck.scene.frames.SceneFile
import dev.vishnuv.realitycheck.scene.frames.Stage
import dev.vishnuv.realitycheck.scene.frames.Throw
import dev.vishnuv.realitycheck.scene.frames.Thrower
import dev.vishnuv.realitycheck.scene.frames.Thrown
import org.junit.Assert.assertEquals
import org.junit.Test

class ClipRowsTest {
    private val scene = SceneFile(
        format = 1,
        name = "Test",
        frames = (0..5).map { "f00$it.webp" },
        clips = linkedMapOf(
            "spare" to Clip(listOf(5), 1f),
            "stone" to Clip(listOf(4), 1f),
            "people" to Clip(listOf(3), 1f),
            "calm" to Clip(listOf(0), 1f),
            "hit" to Clip(listOf(1, 1, 0), 9f),
            "wreck" to Clip(listOf(2), 1f),
        ),
        stages = listOf(Stage(0f, "calm", hit = "hit"), Stage(1f, "wreck", enter = "hit")),
        toss = Throw(thrower = Thrower("people", 0.5f, release = 0), thrown = Thrown("stone", 0.1f, Point(0.5f, 0.5f), ms = 500)),
    )

    @Test fun `rows follow the stages, then the throw, then what's left`() {
        assertEquals(listOf("calm", "hit", "wreck", "people", "stone", "spare"), clipRows(scene).map { it.name })
    }

    @Test fun `a row shows each frame once and plays with the repeats`() {
        val hit = clipRows(scene).first { it.name == "hit" }
        assertEquals(listOf(1, 0), hit.frames)
        assertEquals(listOf(1, 1, 0), hit.playing)
        assertEquals(9f, hit.fps)
    }

    @Test fun `every frame of the scene can be reached`() {
        assertEquals((0..5).toSet(), clipRows(scene).flatMap { it.frames }.toSet())
    }
}
