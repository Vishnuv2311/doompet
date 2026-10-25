package dev.vishnuv.realitycheck.onboarding

import dev.vishnuv.realitycheck.doomscroll.AnimalHealth
import dev.vishnuv.realitycheck.doomscroll.detect.Detectors

val LIMIT_PRESETS: List<Int> = listOf(15, 30, 50, 100)

fun installedReelApps(isInstalled: (String) -> Boolean): List<String> = Detectors.SUPPORTED.filter(isInstalled)

// With no supported app installed there is nothing to pick, so the user may still move on
fun canContinueApps(installed: List<String>, enabled: Set<String>): Boolean =
    installed.isEmpty() || installed.any { it in enabled }

fun parseCustomLimit(text: String): Int? =
    text.trim().takeIf { t -> t.isNotEmpty() && t.all { it.isDigit() } }
        ?.toIntOrNull()
        ?.takeIf { it in AnimalHealth.LIMIT_RANGE }

enum class OnboardingPermission(val required: Boolean) {
    USAGE(true),
    OVERLAY(true),
    NOTIFICATIONS(true),
    // Only the Doom Scroll pet needs it; App Limits must keep working without it
    ACCESSIBILITY(false),
    BATTERY(false),
}

fun canContinuePermissions(granted: Map<OnboardingPermission, Boolean>): Boolean =
    OnboardingPermission.entries.filter { it.required }.all { granted[it] == true }

fun needsAccessibilityConfirm(granted: Map<OnboardingPermission, Boolean>): Boolean =
    granted[OnboardingPermission.ACCESSIBILITY] != true
