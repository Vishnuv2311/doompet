package dev.vishnuv.realitycheck.ui.screens.applist

import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.drawable.toDrawable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.data.model.AppInfo
import dev.vishnuv.realitycheck.data.repository.TrackedAppRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import javax.inject.Inject
import kotlin.math.roundToInt

enum class SortOption {
    USAGE, NAME
}

@HiltViewModel
class AppListViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: TrackedAppRepository
) : ViewModel() {

    private val _installedApps = MutableStateFlow<List<AppInfo>>(emptyList())
    
    private val _apps = MutableStateFlow<List<AppInfo>>(emptyList())
    val apps: StateFlow<List<AppInfo>> = _apps.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sortOption = MutableStateFlow(SortOption.USAGE)
    val sortOption: StateFlow<SortOption> = _sortOption.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    init {
        loadInstalledApps()
        observeTrackedApps()
    }

    private fun observeTrackedApps() {
        viewModelScope.launch {
            combine(_installedApps, repository.getAllTrackedApps()) { installed, tracked ->
                installed.map { app ->
                    val trackedApp = tracked.find { it.packageName == app.packageName }
                    app.copy(
                        limitMinutes = trackedApp?.limitMinutes,
                        isTrackingEnabled = trackedApp?.isTrackingEnabled ?: false
                    )
                }
            }.collect {
                _apps.value = it
            }
        }
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun onSortOptionChanged(option: SortOption) {
        _sortOption.value = option
    }

    private fun loadInstalledApps() {
        viewModelScope.launch {
            _isLoading.value = true
            val installedApps = withContext(Dispatchers.IO) {
                val pm = context.packageManager
                val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
                
                val calendar = Calendar.getInstance()
                calendar.set(Calendar.HOUR_OF_DAY, 0)
                calendar.set(Calendar.MINUTE, 0)
                calendar.set(Calendar.SECOND, 0)
                val startTime = calendar.timeInMillis
                val endTime = System.currentTimeMillis()

                val usageStats = usageStatsManager.queryAndAggregateUsageStats(startTime, endTime)

                // Icons are rasterized here, off the main thread, so list rows don't draw adaptive icons while scrolling
                val iconPx = (ICON_DP * context.resources.displayMetrics.density).roundToInt()

                val packages = pm.getInstalledApplications(PackageManager.GET_META_DATA)
                packages.filter { app ->
                    // Exclude our own app and ensure it's not a system app (unless updated)
                    app.packageName != context.packageName &&
                    ((app.flags and ApplicationInfo.FLAG_SYSTEM) == 0 || 
                    (app.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0)
                }.map { app ->
                    AppInfo(
                        name = app.loadLabel(pm).toString(),
                        packageName = app.packageName,
                        icon = app.loadIcon(pm).toBitmap(iconPx, iconPx).toDrawable(context.resources),
                        usageTimeMillis = usageStats[app.packageName]?.totalTimeInForeground ?: 0L
                    )
                }
            }
            _installedApps.value = installedApps
            _isLoading.value = false
        }
    }
}

// Rows draw icons at 26dp; a little headroom keeps them sharp
private const val ICON_DP = 32
