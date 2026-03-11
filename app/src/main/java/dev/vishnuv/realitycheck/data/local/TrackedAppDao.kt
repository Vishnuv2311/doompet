package dev.vishnuv.realitycheck.data.local

import androidx.room.*
import dev.vishnuv.realitycheck.data.model.TrackedApp
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackedAppDao {
    @Query("SELECT * FROM tracked_apps")
    fun getAllTrackedApps(): Flow<List<TrackedApp>>

    @Query("SELECT * FROM tracked_apps WHERE packageName = :packageName")
    suspend fun getTrackedAppByPackageName(packageName: String): TrackedApp?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrackedApp(trackedApp: TrackedApp)

    @Delete
    suspend fun deleteTrackedApp(trackedApp: TrackedApp)

    @Query("UPDATE tracked_apps SET isTrackingEnabled = :isEnabled WHERE packageName = :packageName")
    suspend fun updateTrackingStatus(packageName: String, isEnabled: Boolean)
}
