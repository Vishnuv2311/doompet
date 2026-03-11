package dev.vishnuv.realitycheck.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tracked_apps")
data class TrackedApp(
    @PrimaryKey
    val packageName: String,
    val limitMinutes: Long,
    val motivationalText: String,
    val imageUri: String? = null,
    val isTrackingEnabled: Boolean = true
)
