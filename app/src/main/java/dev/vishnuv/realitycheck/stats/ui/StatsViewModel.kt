package dev.vishnuv.realitycheck.stats.ui

import android.content.Context
import android.graphics.drawable.Drawable
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.data.repository.TrackedAppRepository
import dev.vishnuv.realitycheck.doomscroll.data.ReelCountRepository
import dev.vishnuv.realitycheck.stats.StatsRange
import dev.vishnuv.realitycheck.stats.UsageHistoryRepository
import dev.vishnuv.realitycheck.stats.dailySeries
import dev.vishnuv.realitycheck.util.lastDays
import dev.vishnuv.realitycheck.util.startOfDay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LimitedAppStats(
    val packageName: String,
    val name: String,
    val icon: Drawable?,
    val limitMinutes: Long,
    // Foreground millis per day, aligned with StatsUiState.days
    val perDay: List<Long>,
) {
    val total: Long get() = perDay.sum()
}

data class StatsUiState(
    val range: StatsRange = StatsRange.WEEK,
    // Local midnights, oldest first; the last one is today
    val days: List<Long> = emptyList(),
    val reelsPerDay: List<Long> = emptyList(),
    // Reel app package to its reels in the range, most first
    val reelsPerApp: List<Pair<String, Long>> = emptyList(),
    val limitedApps: List<LimitedAppStats> = emptyList(),
    // null shows all limited apps added together
    val selectedApp: String? = null,
) {
    val selected: LimitedAppStats? get() = limitedApps.find { it.packageName == selectedApp }

    val usagePerDay: List<Long>
        get() = selected?.perDay ?: days.indices.map { i -> limitedApps.sumOf { it.perDay[i] } }
}

@HiltViewModel
class StatsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    reels: ReelCountRepository,
    trackedApps: TrackedAppRepository,
    private val usageHistory: UsageHistoryRepository,
) : ViewModel() {

    private val range = MutableStateFlow(StatsRange.WEEK)
    private val selectedApp = MutableStateFlow<String?>(null)
    // Moves on each resume, so a screen left open overnight starts the chart at the new day
    private val today = MutableStateFlow(startOfDay(System.currentTimeMillis()))
    // Name and icon per package, looked up once
    private val labels = mutableMapOf<String, Pair<String, Drawable?>>()

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<StatsUiState> = combine(range, today) { r, t -> r to lastDays(t, r.days) }
        .flatMapLatest { (r, days) ->
            combine(
                reels.observeRange(days.first(), days.last()),
                usageHistory.observeRange(days.first(), days.last()),
                trackedApps.getAllTrackedApps(),
                selectedApp,
            ) { reelRows, usageRows, tracked, selected ->
                val counted = reelRows.filter { it.count > 0 }
                val usageByApp = usageRows.groupBy { it.packageName }
                val limited = tracked.map { app ->
                    val (name, icon) = appLabel(app.packageName)
                    LimitedAppStats(
                        packageName = app.packageName,
                        name = name,
                        icon = icon,
                        limitMinutes = app.limitMinutes,
                        perDay = dailySeries(days, usageByApp[app.packageName].orEmpty(), { it.day }, { it.foregroundMillis }),
                    )
                }.sortedByDescending { it.total }
                StatsUiState(
                    range = r,
                    days = days,
                    reelsPerDay = dailySeries(days, counted, { it.day }, { it.count.toLong() }),
                    reelsPerApp = counted.groupBy { it.packageName }
                        .map { (pkg, rows) -> pkg to rows.sumOf { it.count.toLong() } }
                        .sortedByDescending { it.second },
                    limitedApps = limited,
                    // A removed limit drops back to all apps
                    selectedApp = selected?.takeIf { s -> limited.any { it.packageName == s } },
                )
            }
        }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsUiState())

    private fun appLabel(packageName: String): Pair<String, Drawable?> = labels.getOrPut(packageName) {
        val pm = context.packageManager
        try {
            val info = pm.getApplicationInfo(packageName, 0)
            info.loadLabel(pm).toString() to info.loadIcon(pm)
        } catch (e: Exception) {
            // Uninstalled since the limit was set; its history still counts
            packageName to null
        }
    }

    fun setRange(value: StatsRange) {
        range.value = value
    }

    fun selectApp(packageName: String?) {
        selectedApp.value = packageName
    }

    fun refresh() {
        today.value = startOfDay(System.currentTimeMillis())
        viewModelScope.launch {
            try {
                usageHistory.sync()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("StatsViewModel", "Usage history sync failed", e)
            }
        }
    }
}
