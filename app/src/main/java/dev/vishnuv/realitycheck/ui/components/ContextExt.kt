package dev.vishnuv.realitycheck.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper

/** The activity behind a Compose context, which may be wrapped (themes, locale). */
tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
