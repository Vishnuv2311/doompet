package dev.vishnuv.realitycheck.doomscroll.service

import android.content.Context
import android.graphics.PixelFormat
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import dev.vishnuv.realitycheck.doomscroll.Animal
import dev.vishnuv.realitycheck.doomscroll.AnimalState
import dev.vishnuv.realitycheck.service.attachServiceLifecycle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.random.Random

// Owns the two accessibility overlay windows: the draggable animal and a full-screen,
// untouchable arrow layer that only exists while arrows are flying.
class AnimalOverlayController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val savedPosition: () -> Pair<Int, Int>?,
    private val savedSizeDp: () -> Int,
    private val onChanged: (x: Int, y: Int, sizeDp: Int) -> Unit,
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = context.resources.displayMetrics.density
    private var animalSizePx = (DEFAULT_ANIMAL_DP * density).roundToInt()
    private var saveJob: Job? = null

    private val animal = mutableStateOf(Animal.CAT)
    private val shownState = mutableStateOf(AnimalState(0, false))
    private val reaction = mutableStateOf<ReactionEvent?>(null)
    private val todayCount = mutableStateOf(0)
    private var bubbleView: ComposeView? = null
    private var bubbleJob: Job? = null
    private val flights = mutableStateListOf<ArrowFlight>()
    private var nextId = 0L

    private var animalView: ComposeView? = null
    private var animalParams: WindowManager.LayoutParams? = null
    private var arrowView: ComposeView? = null
    private var hideJob: Job? = null
    private var deathStartedAt: Long? = null

    companion object {
        private const val TAG = "AnimalOverlay"
        private const val HIDE_DELAY_MS = 1000L
        private const val MAX_ARROWS_IN_FLIGHT = 2
        private const val SAVE_DELAY_MS = 500L
        private const val BUBBLE_MS = 2500L
        private const val BUBBLE_W_DP = 96
        private const val BUBBLE_H_DP = 64
    }

    fun handle(command: OverlayCommand) {
        when (command) {
            is OverlayCommand.Show -> {
                todayCount.value = command.todayCount
                show(command.animal, command.state)
            }
            OverlayCommand.Hide -> scheduleHide()
            is OverlayCommand.Hit -> hit(command.state, command.justDied)
        }
    }

    private fun show(newAnimal: Animal, state: AnimalState) {
        hideJob?.cancel()
        hideJob = null
        animal.value = newAnimal
        if (animalView == null) {
            shownState.value = state
            addAnimalWindow()
        } else if (flights.isEmpty()) {
            // e.g. limit edited in the app; while arrows fly, the impact applies the new state
            shownState.value = state
        }
    }

    private fun scheduleHide() {
        if (animalView == null || hideJob != null) return
        // Accessibility reports transient non-reel states mid-swipe; don't flicker on them
        hideJob = scope.launch {
            delay(HIDE_DELAY_MS)
            removeWindows()
            hideJob = null
        }
    }

    private fun hit(state: AnimalState, justDied: Boolean) {
        val params = animalParams ?: return
        val wasDead = shownState.value.dead
        if (flights.size >= MAX_ARROWS_IN_FLIGHT) {
            impact(state, reactionFor(justDied, wasDead))
            return
        }
        val metrics = context.resources.displayMetrics
        // Aim at the torso; the last stretch is a straight approach about one pet-height long
        val path = HomingPath.random(
            Random.Default, metrics.widthPixels, metrics.heightPixels,
            toX = params.x + animalSizePx / 2f, toY = params.y + animalSizePx * 0.72f,
            approach = animalSizePx * 0.8f,
        )
        val distance = hypot(path.toX - path.fromX, path.toY - path.fromY)
        val flight = ArrowFlight(nextId++, path, flightMillis(distance, metrics.heightPixels), animalSizePx * 0.55f)
        ensureArrowWindow()
        flights.add(flight)
        scope.launch {
            delay(flight.durationMs.toLong())
            flights.remove(flight)
            // Knock the animal along the arrow's final direction
            val angle = Math.toRadians(path.rotation(1f).toDouble())
            val push = animalSizePx * 0.045f
            impact(state, reactionFor(justDied, wasDead || shownState.value.dead),
                (kotlin.math.sin(angle) * push).toFloat(), (-kotlin.math.cos(angle) * push).toFloat())
            if (flights.isEmpty()) removeArrowWindow()
        }
    }

    private fun impact(state: AnimalState, r: Reaction, pushX: Float = 0f, pushY: Float = 0f) {
        shownState.value = state
        val now = android.os.SystemClock.uptimeMillis()
        if (!shouldPlayReaction(r, deathStartedAt, now)) return
        if (r == Reaction.DEATH) deathStartedAt = now
        reaction.value = ReactionEvent(nextId++, r, pushX, pushY)
    }

    private fun overlayParams(width: Int, height: Int, touchable: Boolean) = WindowManager.LayoutParams(
        width,
        height,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            // Touches outside the animal must reach the reel app underneath
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            (if (touchable) 0 else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE),
        PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP or Gravity.START }

    private fun addAnimalWindow() {
        val metrics = context.resources.displayMetrics
        animalSizePx = (savedSizeDp() * density).roundToInt()
        val params = overlayParams(animalSizePx, animalSizePx, touchable = true).apply {
            val saved = savedPosition()
            // Upper-left is clear of the reel apps' right-hand action buttons and bottom captions
            x = saved?.first ?: (16 * density).roundToInt()
            y = saved?.second ?: (metrics.heightPixels * 0.18f).roundToInt()
        }
        val view = ComposeView(context).apply {
            setContent {
                AnimalOverlayContent(
                    animal = animal.value,
                    state = shownState.value,
                    reaction = reaction.value,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) { detectTapGestures { showBubble(params) } }
                        .pointerInput(Unit) {
                            // One finger moves the animal, pinch resizes it around its centre
                            detectTransformGestures { _, pan, zoom, _ -> moveAndResize(params, pan.x, pan.y, zoom) }
                        },
                )
            }
            attachServiceLifecycle()
        }
        if (addView(view, params)) {
            animalView = view
            animalParams = params
        }
    }

    private fun moveAndResize(params: WindowManager.LayoutParams, dx: Float, dy: Float, zoom: Float) {
        val newSize = (scaledAnimalSize(animalSizePx / density, zoom) * density).roundToInt()
        params.x += dx.roundToInt() - (newSize - animalSizePx) / 2
        params.y += dy.roundToInt() - (newSize - animalSizePx) / 2
        params.width = newSize
        params.height = newSize
        animalSizePx = newSize
        animalView?.let { windowManager.updateViewLayout(it, params) }
        // Gestures stream many small updates; persist once they settle
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(SAVE_DELAY_MS)
            onChanged(params.x, params.y, (animalSizePx / density).roundToInt())
        }
    }

    private fun showBubble(animal: WindowManager.LayoutParams) {
        removeBubble()
        val w = (BUBBLE_W_DP * density).roundToInt()
        val h = (BUBBLE_H_DP * density).roundToInt()
        val (x, y) = bubblePosition(animal.x, animal.y, animalSizePx, w, h, context.resources.displayMetrics.widthPixels)
        val params = overlayParams(w, h, touchable = false).apply {
            this.x = x
            this.y = y
        }
        val view = ComposeView(context).apply {
            setContent {
                Box(Modifier.fillMaxSize(), contentAlignment = if (y < animal.y) Alignment.BottomCenter else Alignment.TopCenter) {
                    CountBubble(todayCount.value, tailDown = y < animal.y)
                }
            }
            attachServiceLifecycle()
        }
        if (addView(view, params)) {
            bubbleView = view
            bubbleJob = scope.launch {
                delay(BUBBLE_MS)
                removeBubble()
            }
        }
    }

    private fun removeBubble() {
        bubbleJob?.cancel()
        bubbleJob = null
        bubbleView?.let { runCatching { windowManager.removeView(it) } }
        bubbleView = null
    }

    private fun ensureArrowWindow() {
        if (arrowView != null) return
        val params = overlayParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            touchable = false,
        )
        val view = ComposeView(context).apply {
            setContent { ArrowLayer(flights) }
            attachServiceLifecycle()
        }
        if (addView(view, params)) arrowView = view
    }

    private fun addView(view: View, params: WindowManager.LayoutParams): Boolean = try {
        windowManager.addView(view, params)
        true
    } catch (e: Exception) {
        Log.e(TAG, "Failed to add overlay window", e)
        false
    }

    private fun removeArrowWindow() {
        arrowView?.let { runCatching { windowManager.removeView(it) } }
        arrowView = null
    }

    private fun removeWindows() {
        removeBubble()
        flights.clear()
        removeArrowWindow()
        animalView?.let { runCatching { windowManager.removeView(it) } }
        animalView = null
        animalParams = null
    }

    fun release() {
        hideJob?.cancel()
        removeWindows()
    }
}
