package dev.vishnuv.realitycheck.ui.blockscreen

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import dev.vishnuv.realitycheck.blockscreen.DesignFont
import dev.vishnuv.realitycheck.blockscreen.PALETTE
import org.junit.Assert.assertEquals
import org.junit.Test

class DesignFontsTest {
    @Test
    fun labelsAreTheMockupsNames() {
        assertEquals(
            listOf("Bold", "Regular", "Serif", "Serif bold", "Italic", "Script", "Impact", "Typewriter"),
            DesignFont.entries.map { it.label() },
        )
    }

    @Test
    fun contrastingIsBlackOnLightAndWhiteOnDark() {
        assertEquals(Color.Black.toArgb(), contrasting(Color.White.toArgb()))
        assertEquals(Color.White.toArgb(), contrasting(Color.Black.toArgb()))
        assertEquals(Color.Black.toArgb(), contrasting(0xFFFFEA00.toInt()))
        assertEquals(Color.White.toArgb(), contrasting(0xFF243640.toInt()))
    }

    @Test
    fun contrastingIsOnlyBlackOrWhiteForEveryPaletteColour() {
        PALETTE.forEach { assert(contrasting(it) == Color.Black.toArgb() || contrasting(it) == Color.White.toArgb()) }
    }
}
