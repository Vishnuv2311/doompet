package dev.vishnuv.realitycheck.ui.home

import android.animation.ValueAnimator
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import org.junit.Assert.*
import org.junit.Rule
import dev.vishnuv.realitycheck.scene.VictimSize
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PetSizeSheetTest {
    @get:Rule val rule = createComposeRule()

    private fun sizeIs(percent: String) = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, percent)

    @Test fun cancelDoesNotWriteDraft() {
        var saved: Int? = null
        var dismissed = false
        rule.setContent { DoomPetTheme { PetSizeSheet(100, Today(0, 30, "Cat", true), { null }, { saved = it }, { dismissed = true }) } }
        rule.onNodeWithText("Large").performScrollTo().performClick()
        rule.runOnIdle { assertNull(saved) }
        rule.onNodeWithContentDescription("Cancel").performScrollTo().performClick()
        rule.runOnIdle { assertNull(saved); assertTrue(dismissed) }
    }

    @Test fun saveWritesSelectedSizeAndDismisses() {
        var saved: Int? = null
        var dismissed = false
        rule.setContent { DoomPetTheme { PetSizeSheet(100, Today(0, 30, "Cat", true), { null }, { saved = it }, { dismissed = true }) } }
        rule.onNodeWithText("Large").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Save size").performScrollTo().performClick()
        rule.waitUntil(5_000) { dismissed }
        rule.runOnIdle { assertEquals(VictimSize.LARGE, saved) }
    }

    @Test fun previewHasPlaybackAndSizeStepControls() {
        rule.setContent { DoomPetTheme { PetSizeSheet(100, Today(0, 30, "Cat", true), { null }, {}, {}) } }
        rule.onNodeWithContentDescription("Pause preview").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Play preview").assertExists()
        rule.onNodeWithContentDescription("Increase pet size").performScrollTo().performClick()
        // The percent under the preview is hidden from TalkBack; the slider says the size instead
        rule.onNode(sizeIs("105%")).assertExists()
        rule.onNodeWithContentDescription("Decrease pet size").performClick()
        rule.onNode(sizeIs("100%")).assertExists()
        rule.onNodeWithContentDescription("Play preview").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Pause preview").assertExists()
    }

    @Test fun landscapeMovesAndPauseFreezesItsPixels() {
        rule.mainClock.autoAdvance = false
        rule.setContent { DoomPetTheme { PetSizeReel(Today(0, 30, "Cat", true), { null }, 100) } }
        rule.mainClock.advanceTimeBy(1_000)
        fun sample(): List<Int> {
            val pixels = rule.onRoot().captureToImage().toPixelMap()
            return buildList {
                // Sample the landscape, avoiding labels, controls and loading/error text.
                for (x in pixels.width / 3 until pixels.width * 2 / 3 step 7) {
                    for (y in pixels.height / 4 until pixels.height / 3 step 7) add(pixels[x, y].hashCode())
                }
            }
        }
        val first = sample()
        rule.mainClock.advanceTimeBy(4_000)
        if (!ValueAnimator.areAnimatorsEnabled()) {
            // Remove animations is on, as on CI's emulator: the reel skips its pan on purpose,
            // so the landscape holds still, playing or not. (An assumption would show as a failure in AGP's report.)
            assertEquals(first, sample())
            rule.onNodeWithContentDescription("Pause preview").performClick()
            rule.mainClock.advanceTimeBy(3_000)
            rule.onNodeWithContentDescription("Play preview").performClick()
            rule.mainClock.advanceTimeBy(3_000)
            assertEquals(first, sample())
            return
        }
        assertNotEquals(first, sample())
        rule.onNodeWithContentDescription("Pause preview").performClick()
        rule.mainClock.advanceTimeBy(100)
        val paused = sample()
        rule.mainClock.advanceTimeBy(3_000)
        assertEquals(paused, sample())
        rule.onNodeWithContentDescription("Play preview").performClick()
        rule.mainClock.advanceTimeBy(3_000)
        assertNotEquals(paused, sample())
    }

    @Test fun saveFailureKeepsSheetOpenForRetry() {
        var dismissed = false
        rule.setContent { DoomPetTheme { PetSizeSheet(140, Today(0, 30, "Cat", true), { null }, { throw java.io.IOException("test") }, { dismissed = true }) } }
        rule.onNodeWithContentDescription("Save size").performScrollTo().performClick()
        rule.onNodeWithText("Couldn't save the size. Try again.").assertExists()
        rule.runOnIdle { assertFalse(dismissed) }
    }
}
