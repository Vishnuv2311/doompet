package dev.vishnuv.realitycheck.data.model

import android.graphics.drawable.Drawable

data class AppInfo(
    val name: String,
    val packageName: String,
    val icon: Drawable? = null,
    val usageTimeMillis: Long = 0,
    val limitMinutes: Long? = null,
    val isTrackingEnabled: Boolean = false
)
