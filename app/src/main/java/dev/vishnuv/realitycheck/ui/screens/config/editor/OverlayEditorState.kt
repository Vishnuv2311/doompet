package dev.vishnuv.realitycheck.ui.screens.config.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import java.util.UUID

// Font choices shown as "Aa" chips above the keyboard, like WhatsApp's status editor
enum class TextFont(
    val label: String,
    val family: FontFamily,
    val weight: FontWeight,
    val style: FontStyle = FontStyle.Normal
) {
    BOLD("Bold", FontFamily.SansSerif, FontWeight.Bold),
    REGULAR("Regular", FontFamily.SansSerif, FontWeight.Normal),
    SERIF("Serif", FontFamily.Serif, FontWeight.Normal),
    SERIF_BOLD("Serif bold", FontFamily.Serif, FontWeight.Bold),
    ITALIC("Italic", FontFamily.Serif, FontWeight.Normal, FontStyle.Italic),
    SCRIPT("Script", FontFamily.Cursive, FontWeight.Normal),
    IMPACT("Impactful", FontFamily.SansSerif, FontWeight.Black),
    TYPEWRITER("Typewriter", FontFamily.Monospace, FontWeight.Normal)
}

// Cycled by the "A" button: plain text, text on a solid pill, text on a translucent pill
enum class TextBackgroundStyle { NONE, SOLID, TRANSLUCENT }

data class TextOverlay(
    val id: String = UUID.randomUUID().toString(),
    val text: String = "",
    val color: Color = Color.White,
    val font: TextFont = TextFont.BOLD,
    val fontSizeSp: Float = 32f,
    val align: TextAlign = TextAlign.Center,
    val background: TextBackgroundStyle = TextBackgroundStyle.NONE,
    val offset: Offset = Offset.Zero,
    val rotation: Float = 0f,
    val scale: Float = 1f
) {
    val textColor: Color
        get() = if (background == TextBackgroundStyle.TRANSLUCENT) color.contrasting() else color

    val pillColor: Color
        get() = when (background) {
            TextBackgroundStyle.NONE -> Color.Transparent
            TextBackgroundStyle.SOLID -> color.contrasting()
            TextBackgroundStyle.TRANSLUCENT -> color.copy(alpha = 0.7f)
        }
}

fun Color.contrasting(): Color = if (luminance() > 0.5f) Color.Black else Color.White

// Background colors for text-only overlays, similar to WhatsApp text status
val statusBackgroundColors = listOf(
    Color(0xFF8BA446), Color(0xFF26C4DC), Color(0xFF57C9FF), Color(0xFF5696FF),
    Color(0xFF7ACBA5), Color(0xFF53C255), Color(0xFFB6B327), Color(0xFFF0B330),
    Color(0xFFFF8A8C), Color(0xFFE5675D), Color(0xFFA62C71), Color(0xFF8294CA),
    Color(0xFFAE8774), Color(0xFF7E90A3), Color(0xFF243640), Color(0xFF000000)
)

data class OverlayState(
    val backgroundColor: Color = statusBackgroundColors.first(),
    val backgroundImageUri: String? = null,
    val textOverlays: List<TextOverlay> = emptyList()
)
