package dev.vishnuv.realitycheck.ui.blockscreen

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performSemanticsAction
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
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// What a screen reader can do in the editor without dragging: each text is a button (select, then edit) with
// Edit and Delete actions, the switch is a switch, and the text tool's Done is a button.
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class BlockEditorAccessibilityTest {
    @get:Rule val rule = createComposeRule()

    private val top = TextLayer("a", "Put it down.", -1, DesignFont.BOLD, Pill.NONE, Align.CENTER, 0.5f, 0.25f, 1f, 0f)
    private val lower = TextLayer("b", "You said 45 minutes.", -1, DesignFont.SERIF, Pill.SOLID, Align.CENTER, 0.5f, 0.5f, 1f, 0f)
    private var state by mutableStateOf(
        EditorState(design = BlockDesign(aspect = 0.45f, background = Background.Colour(PALETTE[3]), layers = listOf(lower, top)), app = "Instagram"),
    )
    private var edited: String? = null
    private var deleted: String? = null
    private val actions = EditorActions(
        select = { id -> state = state.copy(selectedId = id) },
        edit = { id -> edited = id },
        delete = { id -> deleted = id },
        shared = { on -> state = state.copy(shared = on) },
    )

    private val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

    @Test fun aTextIsAButtonThatSelectsThenEdits() {
        rule.setContent { DoomPetTheme { BlockEditorContent(state, actions) } }
        val text = rule.onNodeWithContentDescription("Text: You said 45 minutes.")
        text.assert(isButton)

        text.performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertEquals("b", state.selectedId)
        assertNull(edited)
        text.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Selected"))

        text.performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertEquals("b", edited)
    }

    @Test fun editAndDeleteActions() {
        rule.setContent { DoomPetTheme { BlockEditorContent(state, actions) } }
        val text = rule.onNodeWithContentDescription("Text: Put it down.")
        text.performCustomAccessibilityActionWithLabel("Edit")
        assertEquals("a", edited)
        text.performCustomAccessibilityActionWithLabel("Delete")
        assertEquals("a", deleted)
    }

    @Test fun nothingWorksWhileTyping() {
        state = state.copy(editingId = "b", editing = lower)
        rule.setContent { DoomPetTheme { BlockEditorContent(state, actions) } }
        rule.onNodeWithContentDescription("Text: Put it down.").performCustomAccessibilityActionWithLabel("Delete")
        assertNull(deleted)
        rule.onNodeWithContentDescription("Done").assert(isButton)
    }

    @Test fun theSwitchIsASwitch() {
        rule.setContent { DoomPetTheme { BlockEditorContent(state, actions) } }
        val switch = rule.onNodeWithContentDescription("Use for all limited apps")
        switch.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)).assertIsOff()
        switch.performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        switch.assertIsOn()
    }
}
