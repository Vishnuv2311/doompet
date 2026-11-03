package dev.vishnuv.realitycheck.ui.settings

/**
 * One line of Settings' Permissions group. The layout knows nothing about which permissions exist: callers
 * build the list, so a new permission is one more row. The whole row runs [onOpen], on or off, so a permission
 * that is on can be turned off from the phone's settings too.
 */
data class PermissionRow(
    val title: String,
    val subtitle: String,
    val on: Boolean,
    val onOpen: () -> Unit,
) {
    /** What TalkBack reads for the row. */
    val label: String get() = if (on) "$title, on. $subtitle" else "$title, off. $subtitle. Turn on"
}

fun accessibilityRow(on: Boolean, name: String, onOpen: () -> Unit): PermissionRow =
    PermissionRow("Accessibility", "Counts reels for $name", on, onOpen)
