package dev.vishnuv.realitycheck.pack

import dev.vishnuv.realitycheck.pack.PackFormatTest.Companion.webpVp8x
import dev.vishnuv.realitycheck.scene.frames.SceneFile
import dev.vishnuv.realitycheck.scene.frames.problems
import dev.vishnuv.realitycheck.scene.frames.sceneJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlainSceneTest {
    @Test fun `both sizes are valid scenes`() {
        SceneSize.entries.forEach { size ->
            val scene = plainScene("Auto", size)
            assertEquals(size.frames, scene.frames.size)
            assertEquals(emptyList<String>(), scene.problems())
        }
    }

    @Test fun `every picture is used`() {
        SceneSize.entries.forEach { size ->
            val used = plainScene("Auto", size).clips.values.flatMap { it.frames }.toSet()
            assertEquals(size.name, (0 until size.frames).toSet(), used)
        }
    }

    @Test fun `the stages run calm to the end, and the thrown picture flies`() {
        val scene = plainScene("Auto", SceneSize.NORMAL)
        assertEquals(listOf(Cell.CALM.ordinal), scene.clips.getValue(scene.stages.first().idle).frames)
        assertEquals(listOf(Cell.END.ordinal), scene.clips.getValue(scene.stages.last().idle).frames)
        assertEquals(listOf(Cell.THROWN.ordinal), scene.clips.getValue(scene.toss!!.thrown.clip).frames)
    }

    @Test fun `with more, the second set only adds motion and goes first at fewer frames`() {
        val scene = plainScene("Auto", SceneSize.MORE)
        assertEquals(List(9) { 100 } + List(9) { 40 }, scene.weights)
        assertTrue(scene.clips.getValue("calm").frames.contains(SET_PICTURES + Cell.CALM.ordinal))
    }

    @Test fun `it packs with frames from anywhere`() {
        val json = sceneJson.encodeToString(SceneFile.serializer(), plainScene("Auto", SceneSize.NORMAL))
        val read = buildDraftPack(json, List(9) { webpVp8x(64, 64) }, "draft-1234")
        assertTrue(read.toString(), read is PackRead.Ok)
    }

    @Test fun `the name is the first sentence of the words`() {
        assertEquals("A little yellow auto-rickshaw", sceneNameFrom("a little yellow auto-rickshaw. People throw stones at it.", "My scene"))
        assertEquals("My scene", sceneNameFrom("   ", "My scene"))
        val long = sceneNameFrom("a very long description that goes on and on past forty characters easily", "x")
        assertTrue(long, long.length <= 40 && !long.endsWith(" "))
    }
}
