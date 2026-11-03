package dev.vishnuv.realitycheck.ui.blockscreen

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.blockscreen.DesignFont

// One file per face. Manrope is the app's own variable font, set to 800 here. Inter, Lora, Playfair Display
// and Dancing Script are published only as variable fonts, so their files are the one instance a design
// uses, cut down to Latin; the rest are the published static files. Licences: assets/licenses/fonts/.
@OptIn(ExperimentalTextApi::class)
private val bold = FontFamily(
    Font(R.font.manrope, FontWeight.ExtraBold, variationSettings = FontVariation.Settings(FontVariation.weight(800))),
)
private val regular = FontFamily(Font(R.font.inter_regular, FontWeight.Normal))
private val serif = FontFamily(Font(R.font.lora_medium, FontWeight.Medium))
private val serifBold = FontFamily(Font(R.font.playfair_display_extrabold, FontWeight.ExtraBold))
private val italic = FontFamily(Font(R.font.instrument_serif_italic, FontWeight.Normal, FontStyle.Italic))
private val script = FontFamily(Font(R.font.dancing_script_bold, FontWeight.Bold))
private val impact = FontFamily(Font(R.font.anton_regular, FontWeight.Normal))
private val typewriter = FontFamily(Font(R.font.courier_prime_regular, FontWeight.Normal))

fun DesignFont.family(): FontFamily = when (this) {
    DesignFont.BOLD -> bold
    DesignFont.REGULAR -> regular
    DesignFont.SERIF -> serif
    DesignFont.SERIF_BOLD -> serifBold
    DesignFont.ITALIC -> italic
    DesignFont.SCRIPT -> script
    DesignFont.IMPACT -> impact
    DesignFont.TYPEWRITER -> typewriter
}

/** The mockup's names for the font chips. */
fun DesignFont.label(): String = when (this) {
    DesignFont.BOLD -> "Bold"
    DesignFont.REGULAR -> "Regular"
    DesignFont.SERIF -> "Serif"
    DesignFont.SERIF_BOLD -> "Serif bold"
    DesignFont.ITALIC -> "Italic"
    DesignFont.SCRIPT -> "Script"
    DesignFont.IMPACT -> "Impact"
    DesignFont.TYPEWRITER -> "Typewriter"
}

private fun DesignFont.weight(): FontWeight = when (this) {
    DesignFont.BOLD, DesignFont.SERIF_BOLD -> FontWeight.ExtraBold
    DesignFont.SERIF -> FontWeight.Medium
    DesignFont.SCRIPT -> FontWeight.Bold
    DesignFont.REGULAR, DesignFont.ITALIC, DesignFont.IMPACT, DesignFont.TYPEWRITER -> FontWeight.Normal
}

/**
 * The size of this face against the base size, as in the mockup: Instrument Serif, Dancing Script and Anton
 * run small for their size and Courier Prime large, so each is nudged to look as big as the others.
 */
fun DesignFont.sizeFactor(): Float = when (this) {
    DesignFont.ITALIC -> 1.16f
    DesignFont.SCRIPT -> 1.12f
    DesignFont.IMPACT -> 1.04f
    DesignFont.TYPEWRITER -> 0.96f
    else -> 1f
}

private fun DesignFont.tracking(): TextUnit = when (this) {
    DesignFont.BOLD -> TextUnit(-0.02f, TextUnitType.Em)
    DesignFont.IMPACT -> TextUnit(0.01f, TextUnitType.Em)
    else -> TextUnit(0f, TextUnitType.Em)
}

/**
 * Face, weight, style and tracking for this font, with no synthesised bold or slant (each face is exactly
 * the file asked for). The canvas and the editor's chips and field all style text from this.
 */
fun DesignFont.textStyle(): TextStyle = TextStyle(
    fontFamily = family(),
    fontWeight = weight(),
    fontStyle = if (this == DesignFont.ITALIC) FontStyle.Italic else FontStyle.Normal,
    fontSynthesis = FontSynthesis.None,
    letterSpacing = tracking(),
)
