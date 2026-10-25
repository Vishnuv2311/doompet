package dev.vishnuv.realitycheck.doomscroll.service

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.util.Log
import android.view.Gravity
import android.view.HapticFeedbackConstants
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
import androidx.compose.ui.unit.IntOffset
import dev.vishnuv.realitycheck.BuildConfig
import dev.vishnuv.realitycheck.doomscroll.Animal
import dev.vishnuv.realitycheck.doomscroll.AnimalState
import dev.vishnuv.realitycheck.doomscroll.Weapon
import dev.vishnuv.realitycheck.service.attachServiceLifecycle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.random.Random

// Owns the accessibility overlay windows: the draggable animal and a full-screen,
// untouchable weapon layer that only exists while shots are flying.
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
    // Size before a long press shrank the animal; null when it isn't shrunk
    private var restoreSizeDp: Int? = null

    private val animal = mutableStateOf(Animal.CAT)
    private val shownState = mutableStateOf(AnimalState(0, false))
    private val reaction = mutableStateOf<ReactionEvent?>(null)
    // Horizontal heading of the shot the pet is bracing for (-1..1), null when nothing is incoming
    private val incoming = mutableStateOf<Float?>(null)
    private var pendingImpacts = 0
    private val todayCount = mutableStateOf(0)
    // Arrows stuck in a dead pet: today's count as of the last impact or (re)show, so a new one appears as its arrow lands
    private val stuckCount = mutableStateOf(0)
    private var bubbleView: ComposeView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    // True when the bubble sits above the animal, so its tail points down at it
    private val bubbleAbove = mutableStateOf(true)
    private val volleys = mutableStateListOf<Volley>()
    private val arrowOrigin = mutableStateOf(IntOffset.Zero)
    private val art by lazy { WeaponArt.load(context.resources) }
    private var nextId = 0L
    private var nextShot = 0L
    private val deathGuard = DeathGuard()

    private var animalView: ComposeView? = null
    private var animalParams: WindowManager.LayoutParams? = null
    private var arrowView: ComposeView? = null
    private var hideJob: Job? = null

    companion object {
        private const val TAG = "AnimalOverlay"
        private const val HIDE_DELAY_MS = 1000L
        // Each volley is at most one weapon and five projectiles
        private const val MAX_VOLLEYS_IN_FLIGHT = 2
        private const val SAVE_DELAY_MS = 500L
        // Reel apps' bottom navigation plus the gesture bar; weapons launch above it
        private const val BOTTOM_BAR_DP = 88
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
            is OverlayCommand.Hit -> hit(command.state, command.justDied, command.weapon)
        }
    }

    private fun show(newAnimal: Animal, state: AnimalState) {
        hideJob?.cancel()
        hideJob = null
        animal.value = newAnimal
        // Only a new day or a raised limit shows a living pet once it has died
        if (!state.dead) deathGuard.revived()
        if (animalView == null) {
            shownState.value = state
            stuckCount.value = todayCount.value
            addAnimalWindow()
        } else if (volleys.isEmpty() && !deathGuard.dying) {
            // e.g. limit edited in the app; while shots fly, the impact applies the new state
            shownState.value = state
            stuckCount.value = todayCount.value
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

    private fun hit(state: AnimalState, justDied: Boolean, weapon: Weapon) {
        val params = animalParams ?: return
        val shot = nextShot++
        if (justDied) deathGuard.fatalShotFired(shot)
        val wasDead = shownState.value.dead
        if (volleys.size >= MAX_VOLLEYS_IN_FLIGHT) {
            impact(state, reactionFor(justDied, wasDead), shot, weapon)
            return
        }
        val metrics = context.resources.displayMetrics
        // Aim at the torso; the last stretch is a straight approach about one pet-height long.
        // The shot starts well inside the edge so the whole weapon clears the reel app's bottom bar.
        val path = HomingPath.random(
            Random.Default, metrics.widthPixels, metrics.heightPixels,
            toX = params.x + animalSizePx / 2f, toY = params.y + animalSizePx * 0.72f,
            approach = animalSizePx * 0.8f,
            edgeInset = animalSizePx * WEAPON_SIZE * 0.9f,
            bottomInset = animalSizePx * WEAPON_SIZE * 0.9f + BOTTOM_BAR_DP * density,
        )
        val distance = hypot(path.toX - path.fromX, path.toY - path.fromY)
        val volley = Volley(nextId++, weapon, path, flightMillis(distance, metrics.heightPixels), animalSizePx.toFloat())
        ensureArrowWindow()
        volleys.add(volley)
        val view = animalView
        // The pet sees it coming and braces until the lead projectile lands
        val (headingX, _) = heading(path.rotation(1f))
        val braces = !shownState.value.dead
        if (braces) {
            pendingImpacts++
            incoming.value = headingX
        }
        scope.launch {
            delay(volley.durationMs.toLong())
            if (braces && animalView === view && --pendingImpacts <= 0) {
                pendingImpacts = 0
                incoming.value = null
            }
            // The lead projectile lands: the reel's one impact. A hidden-and-reshown pet doesn't get it late.
            if (animalView === view) {
                val style = volley.style
                val (ux, uy) = heading(path.rotation(1f))
                val (px, py) = clampPush(ux * animalSizePx * style.recoil, uy * animalSizePx * style.recoil, animalSizePx.toFloat())
                impact(state, reactionFor(justDied, wasDead || shownState.value.dead), shot, weapon, px, py)
            }
            // The rest of a burst is visual only
            delay((volley.totalMs - volley.durationMs).toLong())
            volleys.remove(volley)
            if (volleys.isEmpty()) removeArrowWindow()
        }
    }

    private fun impact(state: AnimalState, r: Reaction, shot: Long, weapon: Weapon, pushX: Float = 0f, pushY: Float = 0f) {
        val admitted = deathGuard.admit(r, shot, android.os.SystemClock.uptimeMillis())
        if (admitted == null) return
        // A jolt moves the still body without changing its pose
        if (admitted != Reaction.JOLT) shownState.value = state
        stuckCount.value = todayCount.value
        reaction.value = ReactionEvent(nextId++, admitted, pushX, pushY, weapon)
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
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        // Screen coordinates throughout: don't let system bars or the cutout shift a window down
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) fitInsetsTypes = 0
    }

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
                    incoming = incoming.value,
                    stuckCount = stuckCount.value,
                    count = todayCount.value,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onLongPress = { toggleSmall(params) },
                                onTap = { toggleBubble(params) },
                                // Double tap: open RealityCheck
                                onDoubleTap = { openApp() },
                            )
                        }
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
        layoutAnimal(params, dx, dy, newSize)
    }

    private fun openApp() {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED) ?: return
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't open the app", e)
            return
        }
        // Our own app's events are ignored, so nothing else would hide the pet over it;
        // the next reel detection brings it back
        hideJob?.cancel()
        hideJob = null
        removeWindows()
    }

    private fun toggleSmall(params: WindowManager.LayoutParams) {
        val currentDp = (animalSizePx / density).roundToInt()
        val targetDp = longPressAnimalSize(currentDp, restoreSizeDp)
        restoreSizeDp = if (targetDp < currentDp) currentDp else null
        animalView?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        layoutAnimal(params, 0f, 0f, (targetDp * density).roundToInt())
    }

    // Moves the animal and resizes it around its centre, keeping the bubble attached
    private fun layoutAnimal(params: WindowManager.LayoutParams, dx: Float, dy: Float, newSize: Int) {
        params.x += dx.roundToInt() - (newSize - animalSizePx) / 2
        params.y += dy.roundToInt() - (newSize - animalSizePx) / 2
        params.width = newSize
        params.height = newSize
        animalSizePx = newSize
        animalView?.let { windowManager.updateViewLayout(it, params) }
        bubbleView?.let { view ->
            bubbleParams?.let { placeBubble(it, params) }
            runCatching { windowManager.updateViewLayout(view, bubbleParams) }
        }
        // Gestures stream many small updates; persist once they settle
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(SAVE_DELAY_MS)
            onChanged(params.x, params.y, (animalSizePx / density).roundToInt())
        }
    }

    // One tap shows today's count, the next hides it
    private fun toggleBubble(animal: WindowManager.LayoutParams) {
        if (bubbleView != null) removeBubble() else showBubble(animal)
    }

    private fun showBubble(animal: WindowManager.LayoutParams) {
        val params = overlayParams(
            (BUBBLE_W_DP * density).roundToInt(),
            (BUBBLE_H_DP * density).roundToInt(),
            touchable = false,
        )
        placeBubble(params, animal)
        val view = ComposeView(context).apply {
            setContent {
                val above = bubbleAbove.value
                Box(Modifier.fillMaxSize(), contentAlignment = if (above) Alignment.BottomCenter else Alignment.TopCenter) {
                    CountBubble(todayCount.value, tailDown = above)
                }
            }
            attachServiceLifecycle()
        }
        if (addView(view, params)) {
            bubbleView = view
            bubbleParams = params
        }
    }

    private fun placeBubble(bubble: WindowManager.LayoutParams, animal: WindowManager.LayoutParams) {
        val (x, y) = bubblePosition(
            animal.x, animal.y, animalSizePx, bubble.width, bubble.height,
            context.resources.displayMetrics.widthPixels,
        )
        bubble.x = x
        bubble.y = y
        bubbleAbove.value = y < animal.y
    }

    private fun removeBubble() {
        bubbleView?.let { runCatching { windowManager.removeView(it) } }
        bubbleView = null
        bubbleParams = null
    }

    private fun ensureArrowWindow() {
        if (arrowView != null) return
        val params = overlayParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            touchable = false,
        )
        val view = ComposeView(context).apply {
            setContent { ArrowLayer(volleys, art, arrowOrigin.value) }
            attachServiceLifecycle()
            // Paths are in screen coordinates; if the system still places this window lower, draw shifted back
            addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                val at = IntArray(2).also(v::getLocationOnScreen)
                if (arrowOrigin.value.x != at[0] || arrowOrigin.value.y != at[1]) {
                    if (BuildConfig.DEBUG) Log.d(TAG, "arrow layer origin ${at[0]},${at[1]}")
                    arrowOrigin.value = IntOffset(at[0], at[1])
                }
            }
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
        volleys.clear()
        // A re-added window starts from the current pose, never replaying an old reaction
        reaction.value = null
        incoming.value = null
        pendingImpacts = 0
        deathGuard.fatalShotLost()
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
