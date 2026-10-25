package dev.vishnuv.realitycheck.doomscroll.service

import dev.vishnuv.realitycheck.doomscroll.AnimalHealth

// Small things a living pet does on its own, one at a time with pauses in between
enum class LifeAction { HOP, TURN, WIGGLE, GLANCE, SIGH }

// How alive the pet looks at a health stage. Breathing is a paw-anchored stretch, sway a slow lean;
// both are fractions/degrees on top of the illustrated pose and its own subtle Lottie breathing.
data class LifeStyle(
    val breathPeriodMs: Int,
    val breathAmount: Float,
    val swayDegrees: Float,
    val swayPeriodMs: Int,
    val pauseMs: IntRange,
    val actions: List<LifeAction>,
)

// Energy drains with health: slower, shallower breathing, less sway, longer pauses, and the playful
// actions (hops, turns, wiggles) give way to glances and sighs. A dead pet does nothing at all.
fun lifeStyle(stage: Int, dead: Boolean): LifeStyle? = if (dead) null else when (stage.coerceIn(0, AnimalHealth.ALIVE_STAGES - 1)) {
    0 -> LifeStyle(2_600, 0.035f, 2.5f, 5_200, 1_800..4_000, listOf(LifeAction.HOP, LifeAction.GLANCE, LifeAction.TURN, LifeAction.WIGGLE, LifeAction.HOP))
    1 -> LifeStyle(2_800, 0.03f, 2f, 5_600, 2_500..5_000, listOf(LifeAction.GLANCE, LifeAction.TURN, LifeAction.WIGGLE, LifeAction.HOP))
    2 -> LifeStyle(3_200, 0.025f, 1.4f, 6_000, 3_500..7_000, listOf(LifeAction.GLANCE, LifeAction.TURN, LifeAction.SIGH))
    3 -> LifeStyle(3_600, 0.02f, 1f, 6_600, 5_000..9_000, listOf(LifeAction.SIGH, LifeAction.GLANCE))
    else -> LifeStyle(4_200, 0.016f, 0.6f, 7_200, 7_000..12_000, listOf(LifeAction.SIGH))
}

// Hop height as a fraction of the pet's size; the tallest pet (bunny) has about 6% clear above its ears
const val HOP_HEIGHT = 0.045f
