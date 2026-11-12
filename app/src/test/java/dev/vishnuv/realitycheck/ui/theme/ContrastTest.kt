package dev.vishnuv.realitycheck.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import dev.vishnuv.realitycheck.ui.components.onDanger
import dev.vishnuv.realitycheck.ui.components.tile
import dev.vishnuv.realitycheck.ui.components.tileLine
import org.junit.Test

class ContrastTest {
    @Test fun textReadsOnEverySurface() = listOf(LightRcColors, DarkRcColors).forEach { c ->
        listOf(c.background, c.card, c.sheet).forEach { s ->
            assertTrue(contrast(c.textPrimary, s) >= 4.5)
            assertTrue(contrast(c.textSecondary, s) >= 4.5)
        }
        assertTrue(contrast(c.onAccent, c.accent) >= 4.5)
        assertTrue(contrast(c.onInk, c.ink) >= 4.5)
    }

    // The pets' dark outline sets them off the pool in both themes. Cream fur needs it too in dark; in light
    // a pool dark enough for that reads as a grey smudge on white, so the pool stays pale and the outline does it.
    @Test fun petSeparatesFromThePool() {
        listOf(LightRcColors.stagePool, LightRcColors.stageCold, DarkRcColors.stagePool).forEach { pool ->
            assertTrue(contrast(Color(0xFF2B211C), pool) >= 3.0) // dark outline, panda
        }
        assertTrue(contrast(Color(0xFFF3E6D6), DarkRcColors.stagePool) >= 3.0) // cream fur
    }

    @Test fun lightPoolStaysPale() = listOf(LightRcColors.stagePool, LightRcColors.stageCold).forEach { pool ->
        assertTrue(contrast(pool, LightRcColors.stageEdge) <= 1.25)
    }

    @Test fun sheetStandsOffBackgroundInDark() =
        assertTrue(contrast(DarkRcColors.sheet, DarkRcColors.background) >= 1.25)

    @Test fun greyReadsOnTilesAndWells() = listOf(LightRcColors, DarkRcColors).forEach { c ->
        assertTrue(contrast(c.textSecondary, c.tile) >= 4.5)
        assertTrue(contrast(c.textSecondary, c.card) >= 4.5)
    }

    // Orange words ("Try again", the pet's size, "Put it in"): light's bright orange is 2.6:1 on white, so text
    // takes accentText (light 5.3 on background, 4.86 on card; dark 7.38 and 6.58)
    @Test fun orangeTextReads() = listOf(LightRcColors, DarkRcColors).forEach { c ->
        listOf(c.background, c.card, c.sheet).forEach { s -> assertTrue(contrast(c.accentText, s) >= 4.5) }
    }

    @Test fun darkTextOrangeIsTheOrange() = assertEquals(DarkRcColors.accent, DarkRcColors.accentText)

    @Test fun redReads() = listOf(LightRcColors, DarkRcColors).forEach { c ->
        assertTrue(contrast(c.danger, c.background) >= 4.5)
        assertTrue(contrast(c.onDanger, c.danger) >= 4.5)
    }

    // Ember Stage (owner's pick, 10 Nov): nothing chosen or switched on is a white slab in dark. The state
    // colours are the orange; buttons and segments are a raised warm grey.
    @Test fun darkHasNoWhiteSlabs() = with(DarkRcColors) {
        listOf(ink, selected, segment, switchOn, badge, slider).forEach { assertTrue(it.luminance() < 0.5f) }
    }

    @Test fun darkStatesRead() = with(DarkRcColors) {
        assertTrue(contrast(onInk, ink) >= 4.5)
        assertTrue(contrast(onSelected, selected) >= 4.5)
        assertTrue(contrast(onSegment, segment) >= 4.5)
        assertTrue(contrast(selected, card) >= 3.0)
        assertTrue(contrast(switchOn, card) >= 3.0)
        assertTrue(contrast(switchKnobOn, switchOn) >= 3.0)
        assertTrue(contrast(switchKnobOff, switchTrackOff) >= 3.0)
        assertTrue(contrast(onBadge, badge) >= 3.0)
        assertTrue(contrast(slider, switchTrackOff) >= 3.0)
        assertTrue(contrast(onInverse, inverse) >= 4.5)
        assertTrue(contrast(ring, card) >= 3.0)
        assertTrue(contrast(ring, tile) >= 3.0)
        assertEquals(selected, ring) // a chosen card's ring is the same orange as a chosen chip
    }

    // Rings, the limit pill's edge and empty-frame dashes are drawn in textTertiary (WCAG 1.4.11 asks 3:1)
    @Test fun darkOutlinesRead() = with(DarkRcColors) {
        assertTrue(contrast(textTertiary, background) >= 3.0)
        assertTrue(contrast(textTertiary, card) >= 3.0)
    }

    @Test fun darkSurfacesSeparate() = with(DarkRcColors) {
        assertTrue(contrast(cardLine, background) >= 1.3) // the hairline around cards
        assertTrue(contrast(switchTrackOff, sheet) >= 1.2) // wells inside sheets
    }

    // Light mode was approved on 3 Nov and the dark redesign must not move it
    @Test fun lightIsUnchanged() = with(LightRcColors) {
        val was = listOf(
            background to 0xFFFFFFFF, card to 0xFFF5F5F6, cardRaised to 0xFFFFFFFF, border to 0xFFEBEBED,
            textPrimary to 0xFF1C1C1E, textSecondary to 0xFF6E6E73, textTertiary to 0xFFBDBDC2, ink to 0xFF2A2A2C,
            onInk to 0xFFFFFFFF, onInkSecondary to 0xFF9A9A9F, inkRaised to 0xFF3A3A3D, switchTrackOff to 0xFFE6E6E9,
            danger to 0xFFCF3E3E, accent to 0xFFFE7A02, onAccent to 0xFF1C1C1E, stagePool to 0xFFFFE4CC,
            stageEdge to 0xFFFFFFFF, stageCold to 0xFFE4E9F1, stageFloor to 0x161C1C1EL, stageFloorRim to 0x091C1C1EL,
            sheet to 0xFFFFFFFF, tile to 0xFFFFFFFF, tileLine to 0xFFE6E6E9, onDanger to 0xFFFFFFFF,
            accentText to 0xFFB04F00, // the deeper orange KitCard's tag already used for text
        )
        was.forEach { (now, hex) -> assertEquals(Color(hex), now) }
        // The new state tokens are what light drew before: ink, onInk and the raised card
        listOf(selected, segment, switchOn, badge, slider, inverse).forEach { assertEquals(ink, it) }
        listOf(onSelected, onSegment, switchKnobOn, onBadge, onInverse).forEach { assertEquals(onInk, it) }
        assertEquals(cardRaised, switchKnobOff)
        assertEquals(textPrimary, ring)
        listOf(cardLine, cardGlow, obituaryWash, dangerWash).forEach { assertEquals(Color.Transparent, it) }
    }
}
