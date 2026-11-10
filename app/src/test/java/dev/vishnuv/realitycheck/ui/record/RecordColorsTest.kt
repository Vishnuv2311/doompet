package dev.vishnuv.realitycheck.ui.record

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import dev.vishnuv.realitycheck.ui.theme.DarkRcColors
import dev.vishnuv.realitycheck.ui.theme.LightRcColors
import dev.vishnuv.realitycheck.ui.theme.contrast
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordColorsTest {
    @Test fun facesSeparateFromCells() = listOf(LightRcColors, DarkRcColors).forEach { c ->
        // dayAway is excluded: its face is greyed on purpose
        listOf(RecordColors.day(c), RecordColors.dayDead(c)).forEach { cell ->
            assertTrue(maxOf(contrast(Color(0xFFF3E6D6), cell), contrast(Color(0xFF2B211C), cell)) >= 3.0) // cream fur or dark outline
        }
    }

    @Test fun cellsStandOffTheCard() = listOf(LightRcColors, DarkRcColors).forEach { c ->
        assertTrue(contrast(RecordColors.day(c), c.card) >= 1.08) // dark #2B221B on #1B1B1D is about 1.10
        assertTrue(contrast(RecordColors.dayAway(c), c.card) >= 1.08)
        assertNotEquals(RecordColors.day(c), RecordColors.dayAway(c))
        assertNotEquals(RecordColors.day(c), RecordColors.dayDead(c)) // in dark, dead differs by hue (cold blue), not luminance; the dead pose carries it
    }

    @Test fun countPillsRead() = listOf(LightRcColors, DarkRcColors).forEach { c ->
        listOf(RecordColors.day(c), RecordColors.dayDead(c)).forEach { tile ->
            assertTrue(contrast(c.textPrimary, RecordColors.pill(c).compositeOver(tile)) >= 4.5)
        }
        assertTrue(contrast(RecordColors.onOver(c), c.danger) >= 4.5)
        assertTrue(contrast(c.onInk, c.ink) >= 4.5)
    }

    @Test fun datesRead() = listOf(LightRcColors, DarkRcColors).forEach { c ->
        listOf(RecordColors.day(c), RecordColors.dayDead(c), RecordColors.dayAway(c), c.card).forEach { tile ->
            assertTrue(contrast(RecordColors.date(c).compositeOver(tile), tile) >= 4.5)
        }
    }
}
