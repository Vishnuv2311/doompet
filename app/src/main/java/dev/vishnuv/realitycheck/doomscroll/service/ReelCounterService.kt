package dev.vishnuv.realitycheck.doomscroll.service

import android.accessibilityservice.AccessibilityService
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import dagger.hilt.android.AndroidEntryPoint
import dev.vishnuv.realitycheck.BuildConfig
import dev.vishnuv.realitycheck.doomscroll.Animal
import dev.vishnuv.realitycheck.doomscroll.AnimalHealth
import dev.vishnuv.realitycheck.doomscroll.AnimalState
import dev.vishnuv.realitycheck.doomscroll.ReelCounter
import dev.vishnuv.realitycheck.doomscroll.data.DoomScrollSettings
import dev.vishnuv.realitycheck.doomscroll.data.DoomScrollSettingsRepository
import dev.vishnuv.realitycheck.doomscroll.data.ReelCountRepository
import dev.vishnuv.realitycheck.doomscroll.detect.AccessibilityReelNode
import dev.vishnuv.realitycheck.doomscroll.detect.Detection
import dev.vishnuv.realitycheck.doomscroll.detect.Detectors
import dev.vishnuv.realitycheck.service.BlockState
import dev.vishnuv.realitycheck.util.startOfDay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface OverlayCommand {
    data class Show(val animal: Animal, val state: AnimalState, val todayCount: Int) : OverlayCommand
    data object Hide : OverlayCommand
    data class Hit(val state: AnimalState, val justDied: Boolean) : OverlayCommand
}

@AndroidEntryPoint
class ReelCounterService : AccessibilityService() {

    @Inject
    lateinit var counts: ReelCountRepository

    @Inject
    lateinit var settingsRepository: DoomScrollSettingsRepository

    @Inject
    lateinit var counter: ReelCounter

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val events = MutableSharedFlow<String>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val commands = MutableSharedFlow<OverlayCommand>(extraBufferCapacity = 16)
    private var overlay: AnimalOverlayController? = null

    private var settings = DoomScrollSettings()
    private var totalDay: Long? = null
    private var todayTotal = 0
    // Set as soon as death is recorded, before the DataStore write comes back through settings
    private var diedOnDay: Long? = null
    private var lastDetection: Detection? = null

    companion object {
        private const val TAG = "ReelCounter"
        private const val EVALUATE_INTERVAL_MS = 300L
        private val IGNORED_PACKAGES = setOf("com.android.systemui", "android")

        private val running = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = running.asStateFlow()
    }

    override fun onServiceConnected() {
        running.value = true
        scope.launch { settingsRepository.settings.collect { settings = it } }
        scope.launch {
            // Throttle-latest: a playing video fires content changes nonstop, so a debounce would never settle
            events.conflate().collect { packageName ->
                evaluate(packageName)
                delay(EVALUATE_INTERVAL_MS)
            }
        }
        val controller = AnimalOverlayController(
            context = this,
            scope = scope,
            savedPosition = { settings.animalX?.let { x -> settings.animalY?.let { y -> x to y } } },
            savedSizeDp = { settings.animalSizeDp },
            onChanged = { x, y, size ->
                scope.launch {
                    settingsRepository.setAnimalPosition(x, y)
                    settingsRepository.setAnimalSize(size)
                }
            },
        )
        overlay = controller
        scope.launch {
            commands.collect {
                if (BuildConfig.DEBUG) Log.d(TAG, it.toString())
                controller.handle(it)
            }
        }
        if (BuildConfig.DEBUG) Log.d(TAG, "[${System.identityHashCode(this)}] connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val packageName = event?.packageName?.toString() ?: return
        if (packageName == this.packageName || packageName in IGNORED_PACKAGES) return
        events.tryEmit(packageName)
    }

    private suspend fun evaluate(packageName: String) {
        val s = settings
        val detector = Detectors.forPackage(packageName)
        if (detector == null || !s.enabled || packageName !in s.enabledApps ||
            BlockState.blockedPackage.value == packageName
        ) {
            commands.emit(OverlayCommand.Hide)
            return
        }

        val detection = detect(packageName, detector::detect)
        // Fingerprints hold reel captions, i.e. viewing history; never log them in release
        if (BuildConfig.DEBUG && detection != lastDetection) {
            lastDetection = detection
            Log.d(TAG, "[${System.identityHashCode(this)}] detect $packageName -> $detection")
        }
        if (detection !is Detection.Reel) {
            commands.emit(OverlayCommand.Hide)
            return
        }

        val today = startOfDay(System.currentTimeMillis())
        if (totalDay != today) {
            totalDay = today
            todayTotal = counts.total(today)
        }
        val counted = counter.onDetection(packageName, detection, today)
        if (counted) todayTotal = counts.increment(today, packageName)

        val died = s.diedOnDay ?: diedOnDay
        val justDied = AnimalHealth.shouldRecordDeath(todayTotal, s.dailyLimit, died, today)
        if (justDied) {
            diedOnDay = today
            settingsRepository.setDiedOnDay(today)
        }
        val state = AnimalHealth.state(todayTotal, s.dailyLimit, if (justDied) today else died, today)

        // While death is about to play, keep showing the living animal until the hit lands
        commands.emit(OverlayCommand.Show(s.animal, if (justDied) state.copy(dead = false) else state, todayTotal))
        if (counted || justDied) commands.emit(OverlayCommand.Hit(state, justDied))
    }

    // Third-party trees change under us; any failure is treated as "not a reel" rather than a crash or a count
    private fun detect(packageName: String, detect: (AccessibilityReelNode) -> Detection): Detection = try {
        val root = rootInActiveWindow
        if (root?.packageName?.toString() != packageName) Detection.NotReelScreen else detect(AccessibilityReelNode(root))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Detection failed for $packageName", e)
        Detection.NotReelScreen
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        running.value = false
        overlay?.release()
        overlay = null
        scope.cancel()
        super.onDestroy()
    }
}
