package dev.vishnuv.realitycheck.ui.screens.config

import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.data.model.AppInfo
import dev.vishnuv.realitycheck.data.model.TrackedApp
import dev.vishnuv.realitycheck.data.repository.TrackedAppRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import javax.inject.Inject

@HiltViewModel
class ConfigViewModel @Inject constructor(
    private val repository: TrackedAppRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _trackedApp = MutableStateFlow<TrackedApp?>(null)
    val trackedApp: StateFlow<TrackedApp?> = _trackedApp.asStateFlow()

    private val _saveSuccess = MutableStateFlow(false)
    val saveSuccess: StateFlow<Boolean> = _saveSuccess.asStateFlow()

    private val _appInfo = MutableStateFlow<AppInfo?>(null)
    val appInfo: StateFlow<AppInfo?> = _appInfo.asStateFlow()

    private val _isExistingTimer = MutableStateFlow(false)
    val isExistingTimer: StateFlow<Boolean> = _isExistingTimer.asStateFlow()

    private var pendingImageUri: String? = null
    private var loadedPackageName: String? = null

    fun loadTrackedApp(packageName: String) {
        // Prevent reloading if already loaded for this package to avoid overwriting unsaved changes
        if (loadedPackageName == packageName && _trackedApp.value != null) return
        
        viewModelScope.launch {
            loadedPackageName = packageName
            val app = repository.getTrackedAppByPackageName(packageName)
            _isExistingTimer.value = app != null
            val currentApp = app ?: TrackedApp(
                packageName = packageName,
                limitMinutes = 30,
                motivationalText = "Stay focused!"
            )
            
            _trackedApp.value = if (pendingImageUri != null) {
                currentApp.copy(imageUri = pendingImageUri, motivationalText = "")
            } else {
                currentApp
            }
            pendingImageUri = null
            
            // Load App Info (icon, name, usage)
            _appInfo.value = withContext(Dispatchers.IO) {
                try {
                    val pm = context.packageManager
                    val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
                    
                    val calendar = Calendar.getInstance()
                    calendar.set(Calendar.HOUR_OF_DAY, 0)
                    calendar.set(Calendar.MINUTE, 0)
                    calendar.set(Calendar.SECOND, 0)
                    val startTime = calendar.timeInMillis
                    val endTime = System.currentTimeMillis()

                    val appInfoData = pm.getApplicationInfo(packageName, 0)
                    val label = pm.getApplicationLabel(appInfoData).toString()
                    val icon = pm.getApplicationIcon(appInfoData)

                    val usageStats = usageStatsManager.queryAndAggregateUsageStats(startTime, endTime)
                    val usageTimeMillis = usageStats[packageName]?.totalTimeInForeground ?: 0L

                    AppInfo(
                        name = label,
                        packageName = packageName,
                        icon = icon,
                        usageTimeMillis = usageTimeMillis
                    )
                } catch (e: PackageManager.NameNotFoundException) {
                    null
                }
            }
        }
    }

    fun updateLimit(minutes: Long) {
        _trackedApp.value = _trackedApp.value?.copy(limitMinutes = minutes)
    }

    fun updateMotivationalText(text: String) {
        _trackedApp.value = _trackedApp.value?.copy(motivationalText = text)
    }

    fun updateImageUri(uri: String?) {
        // Always store in pendingImageUri to ensure it persists across potential reloads
        pendingImageUri = uri
        if (_trackedApp.value != null) {
            _trackedApp.value = _trackedApp.value?.copy(imageUri = uri, motivationalText = "")
        }
    }

    fun saveConfig() {
        viewModelScope.launch {
            _trackedApp.value?.let {
                repository.insertTrackedApp(it)
                _saveSuccess.value = true
            }
        }
    }

    fun removeTimer() {
        viewModelScope.launch {
            _trackedApp.value?.let {
                if (_isExistingTimer.value) {
                    repository.deleteTrackedApp(it)
                }
                _saveSuccess.value = true
            }
        }
    }
}
