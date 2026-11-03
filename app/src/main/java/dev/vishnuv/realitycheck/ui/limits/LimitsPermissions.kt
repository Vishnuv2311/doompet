package dev.vishnuv.realitycheck.ui.limits

import dev.vishnuv.realitycheck.ui.settings.PermissionRow

/** Settings' Usage access line: app limits read how long each app has been open, which only this access gives. */
fun usageAccessRow(on: Boolean, onOpen: () -> Unit): PermissionRow =
    PermissionRow("Usage access", "For app limits", on, onOpen)
