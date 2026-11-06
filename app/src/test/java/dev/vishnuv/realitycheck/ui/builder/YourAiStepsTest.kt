package dev.vishnuv.realitycheck.ui.builder

import dev.vishnuv.realitycheck.cloud.YOUR_AI_DEFAULT_FRAMES
import dev.vishnuv.realitycheck.market.Listing
import dev.vishnuv.realitycheck.market.RemixSource
import dev.vishnuv.realitycheck.pack.SceneText
import dev.vishnuv.realitycheck.scene.frames.SceneFile
import dev.vishnuv.realitycheck.scene.frames.sceneJson
import dev.vishnuv.realitycheck.scene.frames.testScene
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YourAiStepsTest {
    private val scene = testScene()
    private val pasted = sceneJson.encodeToString(SceneFile.serializer(), scene)
    private val fresh = YourAiState()
    private val files = (0 until scene.frames.size).map { File("f$it.png") }

    private fun marks(s: YourAiState) = yourAiSteps(s).map { it.mark }

    @Test fun freshStartsAtOne() {
        val steps = yourAiSteps(fresh)
        assertEquals(listOf(StepMark.NOW, StepMark.LATER, StepMark.LATER, StepMark.LATER, StepMark.LATER), steps.map { it.mark })
        assertEquals(
            listOf("Describe it", "Copy the prompt, open your AI", "Paste what it wrote", "Add its pictures", "Check the order"),
            steps.map { it.title },
        )
        assertEquals(listOf(1, 2, 3, 4, 5), steps.map { it.number })
    }

    @Test fun stepsAdvance() {
        val described = fresh.describe(description = "A clay vase", style = KitStyle.CLAY, frames = 20)
        var steps = yourAiSteps(described)
        assertEquals(StepMark.DONE, steps[0].mark)
        assertEquals("“A clay vase” · 3D clay · 20 frames", steps[0].summary)
        assertEquals(StepMark.NOW, steps[1].mark)

        val copied = described.copy(copied = true)
        steps = yourAiSteps(copied)
        assertEquals(StepMark.DONE, steps[1].mark)
        assertEquals("Copied. Paste it into ChatGPT, Gemini or any AI that draws.", steps[1].summary)
        assertEquals(StepMark.NOW, steps[2].mark)

        val read = copied.pastedAs(pasted)
        assertTrue(read.text is SceneText.Ok)
        steps = yourAiSteps(read)
        assertEquals(StepMark.DONE, steps[2].mark)
        assertEquals("Read it: ${scene.frames.size} frames, ${scene.stages.size} stages.", steps[2].summary)
        assertEquals(StepMark.NOW, steps[3].mark)

        val all = read.copy(images = files)
        assertEquals(listOf(StepMark.DONE, StepMark.DONE, StepMark.DONE, StepMark.DONE, StepMark.NOW), marks(all))
    }

    @Test fun fewerOrMorePicturesLeaveStepFourOpen() {
        val read = fresh.describe(description = "x").copy(copied = true).pastedAs(pasted)
        assertEquals(StepMark.NOW, yourAiSteps(read.copy(images = files.drop(1)))[3].mark)
        assertEquals(StepMark.NOW, yourAiSteps(read.copy(images = files + File("extra.png")))[3].mark)
    }

    // Emptying the words reopens step 1, but what the user already did further down stays done
    @Test fun doneStaysDoneWhileAnEarlierStepIsOpen() {
        val s = fresh.copy(copied = true, images = files).pastedAs(pasted)
        val steps = yourAiSteps(s)
        assertEquals(listOf(StepMark.NOW, StepMark.DONE, StepMark.DONE, StepMark.DONE, StepMark.LATER), steps.map { it.mark })
        assertEquals(null, steps[0].summary)
        assertTrue(steps[1].summary != null && steps[2].summary != null && steps[3].summary != null)
        assertEquals(null, steps[4].summary)
    }

    @Test fun badTextIsNotRead() {
        val s = fresh.describe(description = "x").copy(copied = true).pastedAs("not json")
        assertEquals(StepMark.NOW, yourAiSteps(s)[2].mark)
    }

    @Test fun editingUncopies() {
        val s = fresh.copy(copied = true)
        assertFalse(s.describe(description = "x").copied)
        assertFalse(s.describe(style = KitStyle.PIXEL).copied)
        assertFalse(s.describe(frames = 30).copied)
        assertTrue(s.describe().copied)
        assertTrue(s.describe(description = s.description, style = s.style, frames = s.frames).copied)
    }

    @Test fun aPasteNotYetReadIsNoText() {
        assertNull(fresh.copy(pasted = pasted).text)
        assertTrue(fresh.pastedAs(pasted).text is SceneText.Ok)
        assertNull(fresh.pastedAs("  ").text)
    }

    @Test fun prefill() {
        val s = fresh.copy(images = files).pastedAs(pasted)
        val odd = s.prefilled("A jelly", KitStyle.PIXEL, 25)
        assertEquals(YOUR_AI_DEFAULT_FRAMES, odd.frames)
        assertEquals("A jelly", odd.description)
        assertEquals(KitStyle.PIXEL, odd.style)
        assertEquals(30, s.prefilled("A jelly", KitStyle.PIXEL, 30).frames)
        assertEquals(YOUR_AI_DEFAULT_FRAMES, s.prefilled("A jelly", KitStyle.PIXEL, null).frames)
        assertEquals(files, odd.images)
        assertEquals(pasted, odd.pasted)
        assertFalse(s.copy(copied = true).prefilled("A jelly", KitStyle.PIXEL, 30).copied)
    }

    @Test fun counts() {
        assertEquals("14 of 20 pictures" to "6 to go", pictureCount(14, 20))
        assertEquals("20 of 20 pictures" to "All there", pictureCount(20, 20))
        assertEquals("22 of 20 pictures" to "2 too many. Tap one, then Remove.", pictureCount(22, 20))
        assertEquals("5 pictures" to null, pictureCount(5, null))
    }

    private fun listing(frames: Int, id: String = "l1") = Listing(
        id, "Moth vs Lamp", "A moth. Lamps fall on it.", KitStyle.PIXEL, frames, 1, listOf(0f), listOf("s"), "p", 1,
        "moth.ball", "0123456789abcdef", emptyList(), 0, 0,
    )

    @Test fun `a listing fills in its idea, style and nearest frame count, and who to credit`() {
        val s = fresh.copy(copied = true).filledFrom(listing(24))
        assertEquals("A moth. Lamps fall on it.", s.description)
        assertEquals(KitStyle.PIXEL, s.style)
        assertEquals(20, s.frames)
        assertEquals(RemixSource("l1", "Moth vs Lamp", "moth.ball"), s.source)
        assertFalse(s.copied)
        assertEquals(30, fresh.filledFrom(listing(64)).frames)
    }

    @Test fun `the same listing again keeps the user's edits`() {
        val edited = fresh.filledFrom(listing(24)).describe(description = "A moth. My lamp falls on it.")
        assertEquals("A moth. My lamp falls on it.", edited.filledFrom(listing(24)).description)
        assertEquals("A moth. Lamps fall on it.", edited.filledFrom(listing(24, id = "l2")).description)
    }

    @Test fun `leaving a listing drops its credit and its untouched idea, and keeps the pictures`() {
        val filled = fresh.copy(images = files).filledFrom(listing(24))
        val left = filled.leftListing()
        assertEquals(null, left.source)
        assertEquals("", left.description)
        assertEquals(files, left.images)
    }

    @Test fun `leaving a listing keeps words the user wrote`() {
        val edited = fresh.filledFrom(listing(24)).describe(description = "My own words")
        val left = edited.leftListing()
        assertEquals(null, left.source)
        assertEquals("My own words", left.description)
    }

    @Test fun `leaving with no listing changes nothing`() {
        val mine = fresh.describe(description = "a car").copy(copied = true)
        assertEquals(mine, mine.leftListing())
    }

    @Test fun `the Make screen's own words drop a listing's credit`() {
        val s = fresh.filledFrom(listing(24)).prefilled("my car", KitStyle.CARTOON, 20)
        assertEquals(null, s.source)
    }
}
