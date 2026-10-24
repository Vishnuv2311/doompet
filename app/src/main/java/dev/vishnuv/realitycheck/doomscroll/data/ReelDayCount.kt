package dev.vishnuv.realitycheck.doomscroll.data

import androidx.room.Entity

// One row per app per local day; day is the local-midnight epoch millis
@Entity(tableName = "reel_day_counts", primaryKeys = ["day", "packageName"])
data class ReelDayCount(
    val day: Long,
    val packageName: String,
    val count: Int,
)
