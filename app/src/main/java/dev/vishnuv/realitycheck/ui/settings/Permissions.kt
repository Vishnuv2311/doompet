package dev.vishnuv.realitycheck.ui.settings

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str

/**
 * One line of Settings' Permissions group. The layout knows nothing about which permissions exist: callers
 * build the list, so a new permission is one more row. The whole row runs [onOpen], on or off, so a permission
 * that is on can be turned off from the phone's settings too.
 */
data class PermissionRow(
    val title: String,
    val subtitle: String,
    val on: Boolean,
    /** The button's words while off, when "Turn on" isn't the fix. */
    val action: String? = null,
    val onOpen: () -> Unit,
) {
    /** What TalkBack reads for the row. */
    val label: String get() = when {
        on -> str(R.string.permissions_on, title, subtitle)
        action != null -> str(R.string.permissions_stopped_label, title, subtitle, action)
        else -> str(R.string.permissions_off_turn_on, title, subtitle)
    }
}

// stopped: listed as on, but the phone stopped the service, so it isn't "On" and the fix is turning it off and on
fun accessibilityRow(on: Boolean, name: String, stopped: Boolean = false, onOpen: () -> Unit): PermissionRow =
    if (stopped) {
        PermissionRow(str(R.string.permissions_accessibility), str(R.string.permissions_stopped), false, str(R.string.permissions_restart), onOpen)
    } else {
        PermissionRow(str(R.string.permissions_accessibility), str(R.string.permissions_counts_reels_for, name), on, onOpen = onOpen)
    }
