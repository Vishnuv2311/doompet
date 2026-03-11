package dev.vishnuv.realitycheck.data.repository

import dev.vishnuv.realitycheck.data.local.TrackedAppDao
import dev.vishnuv.realitycheck.data.model.TrackedApp
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TrackedAppRepository @Inject constructor(
    private val trackedAppDao: TrackedAppDao
) {
    fun getAllTrackedApps(): Flow<List<TrackedApp>> = trackedAppDao.getAllTrackedApps()

    suspend fun getTrackedAppByPackageName(packageName: String): TrackedApp? =
        trackedAppDao.getTrackedAppByPackageName(packageName)

    suspend fun insertTrackedApp(trackedApp: TrackedApp) =
        trackedAppDao.insertTrackedApp(trackedApp)

    suspend fun deleteTrackedApp(trackedApp: TrackedApp) =
        trackedAppDao.deleteTrackedApp(trackedApp)

    suspend fun updateTrackingStatus(packageName: String, isEnabled: Boolean) =
        trackedAppDao.updateTrackingStatus(packageName, isEnabled)
}
