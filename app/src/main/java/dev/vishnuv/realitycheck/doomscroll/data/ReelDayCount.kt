package dev.vishnuv.realitycheck.doomscroll.data

import androidx.room.ColumnInfo
import androidx.room.Entity

// One row per app per local day; day is the local-midnight epoch millis.
// count is reels actually seen; damage is the pace-weighted hits the pet took for them.
@Entity(tableName = "reel_day_counts", primaryKeys = ["day", "packageName"])
data class ReelDayCount(
    val day: Long,
    val packageName: String,
    val count: Int,
    @ColumnInfo(defaultValue = "0")
    val damage: Int = count,
)

data class DayTotals(val count: Int, val damage: Int)
