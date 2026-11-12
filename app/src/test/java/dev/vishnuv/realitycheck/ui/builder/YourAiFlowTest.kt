package dev.vishnuv.realitycheck.ui.builder

import dev.vishnuv.realitycheck.market.Listing
import dev.vishnuv.realitycheck.market.RemixSource
import dev.vishnuv.realitycheck.pack.CutProblem
import dev.vishnuv.realitycheck.pack.SceneSize
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YourAiFlowTest {
    private val fresh = YourAiState()
    private val files = (0 until 9).map { File("p$it.png") }

    @Test fun `what was added is worked out from the count`() {
        assertEquals(Added.Nothing, readAdded(0, null))
        assertEquals(Added.Sets(1), readAdded(1, null))
        assertEquals(Added.Sets(2), readAdded(2, null))
        assertEquals(Added.Singles(9), readAdded(9, null))
        assertEquals(Added.Singles(18), readAdded(18, null))
        assertEquals(Added.Wrong(4, null), readAdded(4, null))
        assertEquals(Added.Wrong(3, null), readAdded(3, null))
    }

    @Test fun `a zip's plan sets the count`() {
        assertEquals(Added.Planned(12), readAdded(12, 12))
        assertEquals(Added.Wrong(9, 12), readAdded(9, 12))
    }

    @Test fun `what was added sets the size`() {
        assertEquals(SceneSize.NORMAL, Added.Sets(1).size())
        assertEquals(SceneSize.MORE, Added.Sets(2).size())
        assertEquals(SceneSize.NORMAL, Added.Singles(9).size())
        assertEquals(SceneSize.MORE, Added.Singles(18).size())
    }

    @Test fun `problems are said in plain words`() {
        val wrong = addedProblem(Added.Wrong(4, null), planBroken = false)!!
        assertEquals("Wrong number of pictures", wrong.head)
        assertEquals("Add 1 picture of 9, or 9 single ones.", wrong.text)
        // Only the size picked on Describe is named
        assertEquals("Add 2 pictures of 9, or 18 single ones.", addedProblem(Added.Wrong(4, null), planBroken = false, size = SceneSize.MORE)!!.text)
        assertEquals(ProblemAction.REMOVE_ALL, wrong.action)
        assertTrue(wrong.wrongCount)
        assertEquals("Your zip needs 12 pictures and has 9. Ask your AI again.", addedProblem(Added.Wrong(9, 12), planBroken = false)!!.text)
        assertEquals("Square 5 of picture 1 is empty. Ask your AI to redraw it.", cutProblem(CutProblem.Empty(1, 5)).text)
        assertEquals("Picture 3 is empty. Ask your AI to redraw it.", cutProblem(CutProblem.Empty(3, null)).text)
        assertEquals("Picture 2 needs a plain background. Ask your AI to redraw it.", cutProblem(CutProblem.NotPlain(2)).text)
        assertEquals("Picture 1 isn't square. Ask for 3×3.", cutProblem(CutProblem.NotSquare(1)).text)
        assertEquals("Picture 2 won't open.", wontOpenProblem(2).text)
    }

    @Test fun `a picture to blame can be removed alone`() {
        val p = cutProblem(CutProblem.NotPlain(2))
        assertEquals(ProblemAction.REMOVE, p.action)
        assertEquals(2, p.picture)
        assertEquals(4, wontOpenProblem(4).picture)
    }

    @Test fun `a zip plan that can't be read says so instead of the count`() {
        val p = addedProblem(Added.Wrong(5, null), planBroken = true)!!
        assertEquals("The plan in your zip can't be read. Ask your AI again.", p.text)
        assertFalse(p.wrongCount)
        // Counts that work need no plan, broken or not
        assertNull(addedProblem(Added.Singles(9), planBroken = true))
        assertNull(addedProblem(Added.Nothing, planBroken = false))
    }

    @Test fun `a scene that won't play never shows the reader's reason`() {
        assertEquals(ProblemCopy(null, "This scene needs 9 pictures. You added 7.", ProblemAction.ADD_MORE), draftProblem(9, 7))
        assertEquals(ProblemAction.REMOVE_ALL, draftProblem(9, 11).action)
        assertEquals(ProblemCopy(null, "This scene won't play. Ask your AI to make it again.", ProblemAction.START_OVER), draftProblem(9, 9))
        assertEquals(ProblemAction.START_OVER, draftProblem(null, 9).action)
    }

    @Test fun `sending needs enough words`() {
        assertFalse(fresh.describe(description = "a").canSend)
        assertTrue(fresh.describe(description = "a car").canSend)
    }

    @Test fun `back goes one page at a time and stops at the first`() {
        val check = fresh.copy(page = YourAiPage.CHECK, selected = 3)
        assertEquals(YourAiPage.ADD, check.back().page)
        assertNull(check.back().selected)
        assertEquals(YourAiPage.DESCRIBE, check.back().back().page)
        assertEquals(YourAiPage.DESCRIBE, fresh.back().page)
    }

    @Test fun `two taps swap two frames, the same tap lets go`() {
        val s = fresh.copy(frames = (0 until 3).map { DraftFrame(it, null) })
        val swapped = s.tapFrame(0).tapFrame(2)
        assertEquals(listOf(2, 1, 0), swapped.frames.map { it.id })
        assertNull(swapped.selected)
        assertNull(s.tapFrame(1).tapFrame(1).selected)
    }

    @Test fun `the style starts at None, and the row brings in a chosen look from further down`() {
        assertEquals(YourAiLook.NONE, fresh.look)
        assertEquals(LOOK_ROW, lookRow(KitStyle.CARTOON.look()).size)
        val row = lookRow(KitStyle.ORIGAMI.look())
        assertEquals(listOf(YourAiLook.NONE, KitStyle.ORIGAMI.look()), row.take(2))
        assertEquals(LOOK_ROW + 1, row.size)
    }

    @Test fun `words from Our AI arrive with their style as a look, and pictures stay`() {
        val s = fresh.copy(images = files).prefilled("A jelly", KitStyle.PHOTO)
        assertEquals("A jelly", s.description)
        assertEquals(KitStyle.PHOTO.look(), s.look)
        assertEquals(files, s.images)
    }

    private fun listing(id: String = "l1") = Listing(
        id, "Moth vs Lamp", "A moth. Lamps fall on it.", KitStyle.PIXEL, 24, 1, listOf(0f), listOf("s"), "p", 1,
        "moth.ball", "0123456789abcdef", emptyList(), 0, 0,
    )

    @Test fun `a listing fills in its idea and style, and who to credit`() {
        val s = fresh.filledFrom(listing())
        assertEquals("A moth. Lamps fall on it.", s.description)
        assertEquals(KitStyle.PIXEL.look(), s.look)
        assertEquals(RemixSource("l1", "Moth vs Lamp", "moth.ball"), s.source)
    }

    @Test fun `the same listing again keeps the user's edits`() {
        val edited = fresh.filledFrom(listing()).describe(description = "A moth. My lamp falls on it.")
        assertEquals("A moth. My lamp falls on it.", edited.filledFrom(listing()).description)
        assertEquals("A moth. Lamps fall on it.", edited.filledFrom(listing("l2")).description)
    }

    @Test fun `leaving a listing drops its credit and its untouched idea, and keeps words the user wrote`() {
        val left = fresh.copy(images = files).filledFrom(listing()).leftListing()
        assertNull(left.source)
        assertEquals("", left.description)
        assertEquals(files, left.images)
        assertEquals("My own words", fresh.filledFrom(listing()).describe(description = "My own words").leftListing().description)
    }
}
