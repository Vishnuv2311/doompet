package dev.vishnuv.realitycheck.data.model

import androidx.room.Entity

// Foreground time per app per local day (local-midnight epoch millis).
// Android keeps raw usage events for about ten days, so this is our own copy for longer history.
@Entity(tableName = "app_usage_days", primaryKeys = ["day", "packageName"])
data class AppUsageDay(
    val day: Long,
    val packageName: String,
    val foregroundMillis: Long,
)
