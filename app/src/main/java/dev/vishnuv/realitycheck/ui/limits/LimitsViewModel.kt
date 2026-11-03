package dev.vishnuv.realitycheck.ui.limits

import android.content.Context
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.data.AppLimit
import dev.vishnuv.realitycheck.data.AppLimitDao
import dev.vishnuv.realitycheck.limits.InstalledApps
import dev.vishnuv.realitycheck.limits.UsageSource
import dev.vishnuv.realitycheck.limits.UsageToday
import dev.vishnuv.realitycheck.limits.exemptPackages
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LimitsState(val rows: List<AppRow>, val usageGranted: Boolean)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LimitsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: AppLimitDao,
    private val installedApps: InstalledApps,
    private val usageToday: UsageToday,
    private val usageSource: UsageSource,
) : ViewModel() {

    private val iconCache = ConcurrentHashMap<String, ImageBitmap>()
    private val resumes = MutableStateFlow(0)

    // Null while the first load runs. A new limit list or a resume loads again; the newest load wins.
    val state: StateFlow<LimitsState?> = combine(dao.all(), resumes) { limits, _ -> limits }
        .mapLatest { limits -> withContext(Dispatchers.IO) { loadSafely(limits) } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun icon(packageName: String): ImageBitmap? = iconCache[packageName]

    // This view model lives with the activity, so it outlasts the screen: a screen that was left (not rotated)
    // marks what it holds as old, and the next one to open loads again.
    private var stale = true

    fun markStale() {
        stale = true
    }

    /** The first resume of a screen: loads again only if the last screen was left for good. */
    fun refreshIfStale() {
        if (!stale) return
        stale = false
        refresh()
    }

    // Called on every resume: access may have changed in Settings, and apps may have come or gone.
    fun refresh() {
        // The first load is already under way and reads the same things.
        if (state.value != null) resumes.value++
    }

    fun setLimit(packageName: String, minutes: Int) {
        viewModelScope.launch { dao.set(AppLimit(packageName, minutes)) }
    }

    fun removeLimit(packageName: String) {
        viewModelScope.launch { dao.remove(packageName) }
    }

    // A failure in the package manager or the usage read shows an empty list, not a crash
    private fun loadSafely(limits: List<AppLimit>): LimitsState = try {
        load(limits)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        LimitsState(emptyList(), runCatching { usageSource.granted() }.getOrDefault(false))
    }

    private fun load(limits: List<AppLimit>): LimitsState {
        val installed = installedApps.list()
        val iconPx = (ICON_DP * context.resources.displayMetrics.density).roundToInt()
        for (app in installed) {
            if (iconCache.containsKey(app.packageName)) continue
            installedApps.icon(app.packageName, iconPx)?.let { iconCache[app.packageName] = it }
        }
        // With no limit set, nothing reads usage (battery); times show once the first limit exists.
        val used = if (limits.isEmpty() || !usageSource.granted()) null else usageToday.all(System.currentTimeMillis())
        // Access can be taken away mid-read and the read may then come back empty rather than null.
        val granted = usageSource.granted()
        val trusted = if (granted) used else null
        return LimitsState(rowsOf(installed, trusted, limits, exemptPackages(context)), granted)
    }
}

// Rows draw icons at 26 dp and the cards at 40 dp inside a circle; 32 keeps both sharp enough.
private const val ICON_DP = 32
