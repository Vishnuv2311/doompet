package dev.vishnuv.realitycheck.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.max
import kotlin.math.min

/**
 * Monochrome palette sampled from the first design mockup.
 * Dark mode inverts it: the "ink" cards turn light so they still stand out.
 */
@Immutable
data class RcColors(
    val background: Color,
    // Soft grouped cards and rows
    val card: Color,
    // Second level inside a card, e.g. the circle behind a row icon
    val cardRaised: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    // Charcoal feature cards and primary buttons
    val ink: Color,
    val onInk: Color,
    val onInkSecondary: Color,
    // Circle behind icons sitting on an ink card
    val inkRaised: Color,
    val switchTrackOff: Color,
    val danger: Color,
    // The one orange: the main action and health
    val accent: Color,
    val onAccent: Color,
    // Night stage: the spotlight behind the victim is stagePool at its centre and fades to stageEdge
    val stagePool: Color,
    val stageEdge: Color,
    // The spotlight centre once the victim is dead
    val stageCold: Color,
    // The market stage's floor: the light under the victim and its soft edge (translucent)
    val stageFloor: Color,
    val stageFloorRim: Color,
    // Sheets, dialogs and, in dark, big ink surfaces
    val sheet: Color,
    val isDark: Boolean,
)

val LightRcColors = RcColors(
    background = Color(0xFFFFFFFF),
    card = Color(0xFFF5F5F6),
    cardRaised = Color(0xFFFFFFFF),
    border = Color(0xFFEBEBED),
    textPrimary = Color(0xFF1C1C1E),
    textSecondary = Color(0xFF6E6E73),
    textTertiary = Color(0xFFBDBDC2),
    ink = Color(0xFF2A2A2C),
    onInk = Color(0xFFFFFFFF),
    onInkSecondary = Color(0xFF9A9A9F),
    inkRaised = Color(0xFF3A3A3D),
    switchTrackOff = Color(0xFFE6E6E9),
    danger = Color(0xFFCF3E3E),
    accent = Color(0xFFFE7A02),
    onAccent = Color(0xFF1C1C1E),
    stagePool = Color(0xFFFFE4CC),
    stageEdge = Color(0xFFFFFFFF),
    stageCold = Color(0xFFE4E9F1),
    stageFloor = Color(0x161C1C1E),
    stageFloorRim = Color(0x091C1C1E),
    sheet = Color(0xFFFFFFFF),
    isDark = false,
)

val DarkRcColors = RcColors(
    background = Color(0xFF0E0E0F),
    card = Color(0xFF1B1B1D),
    cardRaised = Color(0xFF2A2A2D),
    border = Color(0xFF2A2A2D),
    textPrimary = Color(0xFFF2F2F3),
    textSecondary = Color(0xFF8E8E93),
    textTertiary = Color(0xFF5A5A5F),
    ink = Color(0xFFF2F2F3),
    onInk = Color(0xFF1C1C1E),
    onInkSecondary = Color(0xFF6C6C70),
    inkRaised = Color(0xFFE0E0E2),
    switchTrackOff = Color(0xFF3A3A3D),
    danger = Color(0xFFFF6B6B),
    accent = Color(0xFFFE7A02),
    onAccent = Color(0xFF1C1C1E),
    stagePool = Color(0xFF74726F),
    stageEdge = Color(0xFF0E0E0F),
    stageCold = Color(0xFF4A5563),
    stageFloor = Color(0x1CFFBE82),
    stageFloorRim = Color(0x0BFFBE82),
    sheet = Color(0xFF252527),
    isDark = true,
)

val LocalRcColors = staticCompositionLocalOf { LightRcColors }

/** WCAG contrast ratio of two opaque colours, from 1 to 21. */
fun contrast(a: Color, b: Color): Double {
    val la = a.luminance().toDouble()
    val lb = b.luminance().toDouble()
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
}
