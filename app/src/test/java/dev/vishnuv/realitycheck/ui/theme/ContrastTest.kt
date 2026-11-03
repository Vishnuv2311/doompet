package dev.vishnuv.realitycheck.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertTrue
import dev.vishnuv.realitycheck.ui.components.onDanger
import dev.vishnuv.realitycheck.ui.components.tile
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

    @Test fun petSeparatesFromThePool() = listOf(LightRcColors, DarkRcColors).forEach { c ->
        assertTrue(contrast(Color(0xFFF3E6D6), c.stagePool) >= 3.0) // cream fur
        assertTrue(contrast(Color(0xFF2B211C), c.stagePool) >= 3.0) // dark outline, panda
    }

    @Test fun sheetStandsOffBackgroundInDark() =
        assertTrue(contrast(DarkRcColors.sheet, DarkRcColors.background) >= 1.25)

    @Test fun greyReadsOnTilesAndWells() = listOf(LightRcColors, DarkRcColors).forEach { c ->
        assertTrue(contrast(c.textSecondary, c.tile) >= 4.5)
        assertTrue(contrast(c.textSecondary, c.card) >= 4.5)
    }

    @Test fun redReads() = listOf(LightRcColors, DarkRcColors).forEach { c ->
        assertTrue(contrast(c.danger, c.background) >= 4.5)
        assertTrue(contrast(c.onDanger, c.danger) >= 4.5)
    }
}
