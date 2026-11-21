package dev.vishnuv.realitycheck.ui.onboarding.guide

import androidx.annotation.StringRes
import dev.vishnuv.realitycheck.R

// RESTART: the service is listed as on but disconnected; offer turning it off and on to reconnect it.
enum class GuideKind { USAGE, ACCESSIBILITY, RESTART }

// COLOROS: Oppo, Realme and OnePlus, which share ColorOS's settings; VIVO: vivo and iQOO (Funtouch OS, OriginOS)
enum class Brand { GENERIC, SAMSUNG, XIAOMI, COLOROS, VIVO }

fun brandOf(manufacturer: String): Brand = when (manufacturer.lowercase().trim()) {
    "samsung" -> Brand.SAMSUNG
    "xiaomi", "redmi", "poco" -> Brand.XIAOMI
    "oppo", "realme", "oneplus" -> Brand.COLOROS
    "vivo", "iqoo" -> Brand.VIVO
    else -> Brand.GENERIC
}

/** What the guide animation acts out for a step: tap a list row, flip its switch, or tap the confirm dialog's button. */
enum class StepAction { TAP_ROW, TOGGLE, CONFIRM }

/**
 * One instruction. [label] is the row title for a row that isn't our app (Installed apps), or the button text
 * for [StepAction.CONFIRM]; null means our own icon and name. [turnsOff]: a toggle that flips the switch off.
 */
data class GuideStep(@StringRes val text: Int, val action: StepAction, @StringRes val label: Int? = null, val turnsOff: Boolean = false)

private fun tap(@StringRes text: Int, @StringRes label: Int? = null) = GuideStep(text, StepAction.TAP_ROW, label)
private fun toggle(@StringRes text: Int) = GuideStep(text, StepAction.TOGGLE)
private fun toggleOff(@StringRes text: Int) = GuideStep(text, StepAction.TOGGLE, turnsOff = true)

// Stock Android asks "Turn off DoomPet?" (Pixel, Android 16); not every maker does, so the words say "if asked"
private val confirmOff = GuideStep(R.string.guide_restart_confirm_off, StepAction.CONFIRM, R.string.guide_button_turn_off)
private fun confirm(@StringRes text: Int, @StringRes button: Int) = GuideStep(text, StepAction.CONFIRM, button)

// Brands without their own wording for a kind fall back to the stock Android labels
fun guideSteps(kind: GuideKind, brand: Brand): List<GuideStep> = when (kind) {
    GuideKind.USAGE -> listOf(
        tap(R.string.guide_find_app),
        toggle(if (brand == Brand.SAMSUNG) R.string.guide_samsung_usage_2 else R.string.guide_generic_usage_2),
    )
    GuideKind.ACCESSIBILITY -> when (brand) {
        Brand.SAMSUNG -> listOf(
            tap(R.string.guide_samsung_accessibility_1, R.string.guide_row_installed_apps),
            tap(R.string.guide_samsung_accessibility_2),
            toggle(R.string.guide_samsung_accessibility_3),
        )
        Brand.XIAOMI -> listOf(
            tap(R.string.guide_xiaomi_accessibility_1, R.string.guide_row_downloaded_apps),
            tap(R.string.guide_xiaomi_accessibility_2),
            toggle(R.string.guide_xiaomi_accessibility_3),
            confirm(R.string.guide_xiaomi_accessibility_4, R.string.guide_button_ok),
        )
        // Their Accessibility pages use the stock labels as far as we know (not yet checked on a device)
        Brand.GENERIC, Brand.COLOROS, Brand.VIVO -> listOf(
            tap(R.string.guide_generic_accessibility_1),
            toggle(R.string.guide_generic_accessibility_2),
            confirm(R.string.guide_generic_accessibility_3, R.string.guide_button_allow),
        )
    }
    // The way in is the same as turning it on; the switch already shows on, so it goes off first
    GuideKind.RESTART -> when (brand) {
        Brand.SAMSUNG -> listOf(
            tap(R.string.guide_samsung_accessibility_1, R.string.guide_row_installed_apps),
            tap(R.string.guide_samsung_accessibility_2),
            toggleOff(R.string.guide_restart_off),
            confirmOff,
            toggle(R.string.guide_samsung_restart_on),
        )
        Brand.XIAOMI -> listOf(
            tap(R.string.guide_xiaomi_accessibility_1, R.string.guide_row_downloaded_apps),
            tap(R.string.guide_xiaomi_accessibility_2),
            toggleOff(R.string.guide_restart_off),
            confirmOff,
            toggle(R.string.guide_restart_on),
            confirm(R.string.guide_xiaomi_accessibility_4, R.string.guide_button_ok),
        )
        Brand.GENERIC, Brand.COLOROS, Brand.VIVO -> listOf(
            tap(R.string.guide_generic_accessibility_1),
            toggleOff(R.string.guide_restart_off),
            confirmOff,
            toggle(R.string.guide_restart_on),
            confirm(R.string.guide_generic_accessibility_3, R.string.guide_button_allow),
        )
    }
}

@StringRes
fun guideTitle(kind: GuideKind): Int = when (kind) {
    GuideKind.USAGE -> R.string.guide_title_usage
    GuideKind.ACCESSIBILITY -> R.string.guide_title_accessibility
    GuideKind.RESTART -> R.string.guide_title_restart
}

// The service also connects after app updates or when enabled from the Doom Scroll tab; only a guide we opened may pull the app forward
fun shouldReturnOnAccessibilityConnect(pending: GuideKind?): Boolean = pending == GuideKind.ACCESSIBILITY || pending == GuideKind.RESTART

// Back from turning a stopped service off and on: help prevent another stop, so the makers that do get
// their Keep running steps next
fun keepRunningAfter(pending: GuideKind?, brand: Brand): Boolean = pending == GuideKind.RESTART && stopsServices(brand)

/**
 * Direct mode (no card) must never sit on screen as an empty window. Once Settings has been opened, any resume
 * outside picture-in-picture (the PiP window was expanded, or the activity was restored after the process died)
 * means there is nothing left to show.
 */
fun directModeShouldFinish(leavingForSettings: Boolean, inPip: Boolean): Boolean = leavingForSettings && !inPip
