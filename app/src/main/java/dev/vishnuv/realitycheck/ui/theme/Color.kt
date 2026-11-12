package dev.vishnuv.realitycheck.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.max
import kotlin.math.min

/**
 * Monochrome palette sampled from the first design mockup, with one orange.
 * Dark is "Ember Stage" (owner's pick, 10 Nov; options in design-preview/): greys tinted warm toward the orange,
 * ink as a raised warm grey instead of near-white, and the orange as the colour of anything chosen or on.
 * Light keeps its 3 Nov values; every state token below is light's ink, onInk or cardRaised there.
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
    // The dot that says something is on and working
    val live: Color,
    // The one orange: the main action and health
    val accent: Color,
    val onAccent: Color,
    // The orange as text or a small icon on background, card or sheet: deeper in light (the bright orange reads
    // 2.6:1 on white), the same orange in dark
    val accentText: Color,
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
    // Anything chosen: chips, presets, the in-use chip, today's count pill and bar, the active page dot
    val selected: Color,
    val onSelected: Color,
    // The chosen part of a segmented control
    val segment: Color,
    val onSegment: Color,
    // RcSwitch: the track when on and the knob in each state (the off track is switchTrackOff)
    val switchOn: Color,
    val switchKnobOn: Color,
    val switchKnobOff: Color,
    // Check badges, ticked boxes and the round "make" button
    val badge: Color,
    val onBadge: Color,
    // Slider thumbs and fills, limit bars
    val slider: Color,
    // Ink that flips with the theme (charcoal in light, near-white in dark): the reel mock and glass over a stage
    val inverse: Color,
    val onInverse: Color,
    // The ring around a chosen card, swatch or today's cell
    val ring: Color,
    // Dark only (transparent in light): the hairline around cards and ink buttons, the faint light on a card's top,
    // and the wash a sheet carries for what it means (cold on the obituary, red on a destructive confirm)
    val cardLine: Color,
    val inkLine: Color,
    val cardGlow: Color,
    val obituaryWash: Color,
    val dangerWash: Color,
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
    live = Color(0xFF2E9E4F),
    accent = Color(0xFFFE7A02),
    onAccent = Color(0xFF1C1C1E),
    accentText = Color(0xFFB04F00),
    stagePool = Color(0xFFFFE4CC),
    stageEdge = Color(0xFFFFFFFF),
    stageCold = Color(0xFFE4E9F1),
    stageFloor = Color(0x161C1C1E),
    stageFloorRim = Color(0x091C1C1E),
    sheet = Color(0xFFFFFFFF),
    selected = Color(0xFF2A2A2C),
    onSelected = Color(0xFFFFFFFF),
    segment = Color(0xFF2A2A2C),
    onSegment = Color(0xFFFFFFFF),
    switchOn = Color(0xFF2A2A2C),
    switchKnobOn = Color(0xFFFFFFFF),
    switchKnobOff = Color(0xFFFFFFFF),
    badge = Color(0xFF2A2A2C),
    onBadge = Color(0xFFFFFFFF),
    slider = Color(0xFF2A2A2C),
    inverse = Color(0xFF2A2A2C),
    onInverse = Color(0xFFFFFFFF),
    ring = Color(0xFF1C1C1E),
    cardLine = Color.Transparent,
    inkLine = Color.Transparent,
    cardGlow = Color.Transparent,
    obituaryWash = Color.Transparent,
    dangerWash = Color.Transparent,
    isDark = false,
)

val DarkRcColors = RcColors(
    background = Color(0xFF0F0D0C),
    card = Color(0xFF1E1A17),
    cardRaised = Color(0xFF342E2A),
    border = Color(0xFF332D29),
    textPrimary = Color(0xFFF4EEE8),
    textSecondary = Color(0xFFA89F97),
    textTertiary = Color(0xFF7D746C),
    ink = Color(0xFF3A332E),
    onInk = Color(0xFFF4EEE8),
    onInkSecondary = Color(0xFFA89F97),
    inkRaised = Color(0xFF4A423C),
    switchTrackOff = Color(0xFF3D3631),
    danger = Color(0xFFFF6B5E),
    live = Color(0xFF4CC872),
    accent = Color(0xFFFE7A02),
    onAccent = Color(0xFF160C04),
    accentText = Color(0xFFFE7A02),
    // Warm, but as bright as the old grey pool: cream fur and the dark outline both stay 3:1 off it
    stagePool = Color(0xFF84705E),
    stageEdge = Color(0xFF0F0D0C),
    // Moonlight once the pet is gone
    stageCold = Color(0xFF4A5568),
    stageFloor = Color(0x1CFFBE82),
    stageFloorRim = Color(0x0BFFBE82),
    sheet = Color(0xFF2A2522),
    selected = Color(0xFFFE7A02),
    onSelected = Color(0xFF160C04),
    segment = Color(0xFF433B35),
    onSegment = Color(0xFFF4EEE8),
    switchOn = Color(0xFFFE7A02),
    switchKnobOn = Color(0xFF160C04),
    switchKnobOff = Color(0xFF8C827A),
    badge = Color(0xFFFE7A02),
    onBadge = Color(0xFF160C04),
    slider = Color(0xFFFE7A02),
    inverse = Color(0xFFF4EEE8),
    onInverse = Color(0xFF1A1512),
    ring = Color(0xFFFE7A02),
    cardLine = Color(0xFF332D29),
    inkLine = Color(0xFF51483F),
    cardGlow = Color(0x0DFFECDC),
    obituaryWash = Color(0x1F7896BE),
    dangerWash = Color(0x24FF6B5E),
    isDark = true,
)

val LocalRcColors = staticCompositionLocalOf { LightRcColors }

/** WCAG contrast ratio of two opaque colours, from 1 to 21. */
fun contrast(a: Color, b: Color): Double {
    val la = a.luminance().toDouble()
    val lb = b.luminance().toDouble()
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
}
