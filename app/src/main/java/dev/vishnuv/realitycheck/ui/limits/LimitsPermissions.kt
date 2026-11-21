package dev.vishnuv.realitycheck.ui.limits

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.ui.settings.PermissionRow

/** Settings' Usage access line: app limits read how long each app has been open, which only this access gives. */
fun usageAccessRow(on: Boolean, onOpen: () -> Unit): PermissionRow =
    PermissionRow(str(R.string.limits_permissions_usage_access), str(R.string.limits_permissions_for_app_limits), on, onOpen = onOpen)
