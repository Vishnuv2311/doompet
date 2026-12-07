package dev.vishnuv.realitycheck.ui.blockscreen

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.vishnuv.realitycheck.blockscreen.Align
import dev.vishnuv.realitycheck.blockscreen.Background
import dev.vishnuv.realitycheck.blockscreen.BlockDesign
import dev.vishnuv.realitycheck.blockscreen.DesignFont
import dev.vishnuv.realitycheck.blockscreen.PALETTE
import dev.vishnuv.realitycheck.blockscreen.Pill
import dev.vishnuv.realitycheck.blockscreen.TextLayer
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// A drag draws the moving text through its own graphics layer: the editor's body (and with it DesignCanvas)
// recomposes when the drag starts and when it ends, never for the moves in between.
@RunWith(AndroidJUnit4::class)
class BlockEditorRecompositionTest {
    @get:Rule val rule = createComposeRule()

    @Test fun movesBetweenStartAndEndRecomposeNothing() {
        // The drag goes up and left, away from the centre lines, the ghost band and the bin (all right of or below
        // the text), so no guide or highlight flips mid-drag on any screen size
        val layer = TextLayer("a", "Put it down.", -1, DesignFont.BOLD, Pill.NONE, Align.CENTER, 0.3f, 0.3f, 1f, 0f)
        var state by mutableStateOf(
            EditorState(design = BlockDesign(aspect = 0.45f, background = Background.Colour(PALETTE[3]), layers = listOf(layer)), app = "Instagram"),
        )
        val actions = EditorActions(
            select = { id -> state = state.copy(selectedId = id) },
            transform = { moved ->
                val design = state.design!!
                state = state.copy(design = design.copy(layers = design.layers.map { if (it.id == moved.id) moved else it }))
            },
        )
        var compositions = 0
        rule.setContent { DoomPetTheme { BlockEditorContent(state, actions) { compositions++ } } }

        val text = rule.onNodeWithContentDescription("Text: Put it down.")
        text.performTouchInput {
            down(center)
            moveBy(Offset(-(viewConfiguration.touchSlop + 8f), 0f))
        }
        rule.waitForIdle()
        val started = compositions

        // Steps in the text's own width, which scales with the canvas: 40 fixed 3 px steps reach the centre line
        // on a 320 px wide screen (CI's emulator before it had a profile)
        text.performTouchInput { repeat(40) { moveBy(Offset(-width / 200f, -width / 300f)) } }
        rule.waitForIdle()
        assertEquals("recompositions during the moves", started, compositions)

        text.performTouchInput { up() }
        rule.waitForIdle()
        assertTrue("the move lands once, at the end", compositions > started)
        assertTrue(state.design!!.layers.single().cx < 0.3f)
        assertTrue(state.design!!.layers.single().cy < 0.3f)
    }
}
