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

    @Test fun redReads() = listOf(LightRcColors, DarkRcColors).forEach { c ->
        assertTrue(contrast(c.danger, c.background) >= 4.5)
        assertTrue(contrast(c.onDanger, c.danger) >= 4.5)
    }
}
