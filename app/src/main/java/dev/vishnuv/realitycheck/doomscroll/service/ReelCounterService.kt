package dev.vishnuv.realitycheck.doomscroll.service

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import dagger.hilt.android.AndroidEntryPoint
import dev.vishnuv.realitycheck.BuildConfig
import dev.vishnuv.realitycheck.doomscroll.Animal
import dev.vishnuv.realitycheck.doomscroll.AnimalState
import dev.vishnuv.realitycheck.doomscroll.ReelCounter
import dev.vishnuv.realitycheck.doomscroll.ReelEvaluator
import dev.vishnuv.realitycheck.doomscroll.ReelScoring
import dev.vishnuv.realitycheck.doomscroll.ReelStore
import dev.vishnuv.realitycheck.doomscroll.ScrollTempo
import dev.vishnuv.realitycheck.doomscroll.Weapon
import dev.vishnuv.realitycheck.doomscroll.data.DayTotals
import dev.vishnuv.realitycheck.doomscroll.data.DoomScrollSettings
import dev.vishnuv.realitycheck.doomscroll.data.DoomScrollSettingsRepository
import dev.vishnuv.realitycheck.doomscroll.data.ReelCountRepository
import dev.vishnuv.realitycheck.doomscroll.detect.AccessibilityReelNode
import dev.vishnuv.realitycheck.doomscroll.detect.Detection
import dev.vishnuv.realitycheck.doomscroll.detect.Detectors
import dev.vishnuv.realitycheck.onboarding.guide.PermissionGuide
import dev.vishnuv.realitycheck.service.BlockState
import dev.vishnuv.realitycheck.util.startOfDay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface OverlayCommand {
    data class Show(val animal: Animal, val state: AnimalState, val todayCount: Int) : OverlayCommand
    data object Hide : OverlayCommand
    data class Hit(val state: AnimalState, val justDied: Boolean, val weapon: Weapon) : OverlayCommand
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
    private val pacer = EvaluationPacer(SystemClock::elapsedRealtime)
    private val commands = MutableSharedFlow<OverlayCommand>(extraBufferCapacity = 16)
    private var overlay: AnimalOverlayController? = null

    // Null until DataStore's first read: defaults must never count, kill or show the pet
    @Volatile
    private var settings: DoomScrollSettings? = null
    private var lastDetection: Detection? = null
    // A new evaluator, and so a fresh scroll pace, every time the service connects
    private lateinit var evaluator: ReelEvaluator

    companion object {
        private const val TAG = "ReelCounter"
        private val IGNORED_PACKAGES = setOf("com.android.systemui", "android")

        private val running = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = running.asStateFlow()
    }

    override fun onServiceConnected() {
        running.value = true
        PermissionGuide.onAccessibilityConnected(this)
        evaluator = ReelEvaluator(ReelScoring(counter, ScrollTempo()), store())
        scope.launch { settingsRepository.settings.collect { settings = it } }
        // Tree reads are binder calls into the reel app; keep them off the thread that animates the overlay.
        // One thread, so the stateful detectors and the evaluator are never touched concurrently.
        scope.launch(Dispatchers.Default.limitedParallelism(1)) {
            pacer.run { packageName -> evaluate(packageName).forEach { commands.emit(it) } }
        }
        // evaluate() hides the pet under the block overlay, which fires no events of its own
        scope.launch { BlockState.blockedPackage.drop(1).collect { pacer.poke() } }
        val controller = AnimalOverlayController(
            context = this,
            scope = scope,
            savedPosition = { settings?.let { s -> s.animalX?.let { x -> s.animalY?.let { y -> x to y } } } },
            savedSizeDp = { settings?.animalSizeDp ?: DEFAULT_ANIMAL_DP },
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
        val kind = when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> EvaluationPacer.Kind.SCROLL
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> EvaluationPacer.Kind.WINDOW
            else -> EvaluationPacer.Kind.CONTENT
        }
        pacer.onEvent(packageName, kind)
    }

    private suspend fun evaluate(packageName: String): List<OverlayCommand> {
        val s = settings ?: return emptyList()
        val detector = Detectors.forPackage(packageName)
        if (detector == null || !s.enabled || packageName !in s.enabledApps ||
            BlockState.blockedPackage.value == packageName
        ) {
            return evaluator.offTracking()
        }

        val detection = detect(packageName, detector::detect)
        // Fingerprints hold reel captions, i.e. viewing history; never log them in release
        if (BuildConfig.DEBUG && detection != lastDetection) {
            lastDetection = detection
            Log.d(TAG, "[${System.identityHashCode(this)}] detect $packageName -> $detection")
        }
        return evaluator.evaluate(
            packageName, detection, s,
            today = startOfDay(System.currentTimeMillis()),
            now = SystemClock.elapsedRealtime(),
        )
    }

    private fun store() = object : ReelStore {
        override suspend fun totals(day: Long): DayTotals = counts.totals(day)
        override suspend fun increment(day: Long, packageName: String, damage: Int): DayTotals =
            counts.increment(day, packageName, damage)
        override suspend fun recordDeath(day: Long) {
            settingsRepository.setDiedOnDay(day)
        }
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
