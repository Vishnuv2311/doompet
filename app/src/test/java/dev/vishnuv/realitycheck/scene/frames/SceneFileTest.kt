package dev.vishnuv.realitycheck.scene.frames

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneFileTest {
    private fun SceneFile.withClip(name: String, clip: Clip) = copy(clips = clips + (name to clip))

    private fun hasProblem(scene: SceneFile, vararg words: String) =
        assertTrue("expected a problem with ${words.toList()} in ${scene.problems()}", scene.problems().any { p -> words.all { it in p } })

    @Test fun `a valid scene has no problems and survives a round trip`() {
        assertEquals(emptyList<String>(), testScene().problems())
        val text = sceneJson.encodeToString(SceneFile.serializer(), testScene())
        assertEquals(ParsedScene.Ok(testScene()), parseScene(text))
        assertTrue(text.contains("\"throw\""))
    }

    @Test fun `a clip pointing at a missing frame is a problem`() {
        hasProblem(testScene().withClip("hit0", Clip(listOf(12), 10f)), "hit0", "12")
    }

    @Test fun `a stage naming a missing clip is a problem`() {
        val s = testScene()
        hasProblem(s.copy(stages = listOf(Stage(0f, "nope")) + s.stages.drop(1)), "nope")
        hasProblem(s.copy(stages = s.stages.dropLast(1) + Stage(1f, "dead", enter = "gone")), "gone")
    }

    @Test fun `stages start at 0, rise, and end at 1`() {
        val s = testScene()
        hasProblem(s.copy(stages = listOf(Stage(0.1f, "idle0"), Stage(1f, "dead"))), "stage")
        hasProblem(s.copy(stages = listOf(Stage(0f, "idle0"), Stage(0.5f, "idle1"), Stage(0.5f, "idle1"), Stage(1f, "dead"))), "stage")
        hasProblem(s.copy(stages = listOf(Stage(0f, "idle0"), Stage(0.9f, "dead"))), "stage")
        hasProblem(s.copy(stages = listOf(Stage(0f, "idle0"))), "stage")
    }

    @Test fun `frame names are flat webp names`() {
        val s = testScene()
        for (bad in listOf("../a.webp", "a/b.webp", "A.PNG", "")) {
            hasProblem(s.copy(frames = s.frames.dropLast(1) + bad), "frame")
        }
        hasProblem(s.copy(frames = s.frames.dropLast(1) + s.frames.first()), "frame", s.frames.first())
    }

    @Test fun `fps 0, an empty clip and a 0 ms flight are problems`() {
        val s = testScene()
        hasProblem(s.withClip("hit0", Clip(listOf(2), 0f)), "hit0", "fps")
        hasProblem(s.withClip("hit0", Clip(emptyList(), 10f)), "hit0")
        hasProblem(s.copy(toss = testThrow().let { it.copy(thrown = it.thrown.copy(ms = 0)) }), "ms")
    }

    @Test fun `the release frame must be in the thrower's clip`() {
        hasProblem(testScene(testThrow().let { it.copy(thrower = it.thrower!!.copy(release = 4)) }), "release")
    }

    @Test fun `the stage box must fit the target window`() {
        val s = testScene()
        hasProblem(s.copy(box = StageBox(3f, 0.6f, 0f)), "box")
        hasProblem(s.copy(box = StageBox(2.5f, 0f, 0f)), "box")
        assertEquals(emptyList<String>(), s.copy(box = StageBox(2f, 0.5f, 0.5f)).problems())
    }

    @Test fun `throw edges cannot be empty`() {
        hasProblem(testScene(testThrow(edges = emptyList())), "edges")
        hasProblem(testScene(testThrow(edges = listOf(Side.LEFT, Side.LEFT))), "edges")
    }

    @Test fun `weights are one per frame, 1 to 100`() {
        val s = testScene()
        val ok = s.copy(weights = List(12) { 50 })
        assertEquals(emptyList<String>(), ok.problems())
        assertEquals(ParsedScene.Ok(ok), parseScene(sceneJson.encodeToString(SceneFile.serializer(), ok)))
        hasProblem(s.copy(weights = List(11) { 50 }), "weights", "12")
        hasProblem(s.copy(weights = List(11) { 50 } + 0), "weights", "0")
        hasProblem(s.copy(weights = List(11) { 50 } + 101), "weights", "101")
    }

    @Test fun `a scene has at most 300 frames`() {
        val s = testScene()
        fun withFrames(n: Int) = s.copy(frames = (0 until n).map { "f%03d.webp".format(it) })
        assertEquals(emptyList<String>(), withFrames(300).problems())
        hasProblem(withFrames(301), "frames", "300")
    }

    @Test fun `only format 1 is played`() {
        hasProblem(testScene().copy(format = 2), "format")
    }

    @Test fun `text that is not a scene is a problem, not a crash`() {
        for (t in listOf("", "{", "[]", "{\"format\":1}", "null")) assertTrue(t, parseScene(t) is ParsedScene.Bad)
    }

    @Test fun `unknown fields are ignored`() {
        val text = sceneJson.encodeToString(SceneFile.serializer(), testScene())
            .replaceFirst("{", "{\"mood\":\"happy\",")
            .replace("\"fps\":", "\"mood\":\"sad\",\"fps\":")
        assertEquals(ParsedScene.Ok(testScene()), parseScene(text))
    }
}
