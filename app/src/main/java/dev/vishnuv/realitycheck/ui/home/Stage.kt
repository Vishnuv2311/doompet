package dev.vishnuv.realitycheck.ui.home

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import dev.vishnuv.realitycheck.ui.components.RcMotion
import dev.vishnuv.realitycheck.ui.components.rememberMotionOn
import kotlinx.coroutines.launch
import android.view.View
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import dev.vishnuv.realitycheck.overlay.LayoutHost
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.overlay.SceneOverlay
import dev.vishnuv.realitycheck.overlay.ScenePlayer
import dev.vishnuv.realitycheck.scene.Motion
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlin.math.roundToInt

// The home's stage: the live scene in a spotlight, played by the same overlay code that sits over the reel
// apps. The pet is petSize square, centred across the stage and petY down it; the spotlight is centred just
// below it.
// A reel counted while the home is on screen lands as a hit; any other change just shows the new state.
@Composable
fun Stage(
    prepare: suspend (Int) -> PreparedScene?,
    count: Int,
    limit: Int,
    dead: Boolean,
    description: String,
    petY: Dp,
    petSize: Dp,
    modifier: Modifier = Modifier,
    // Where a card starts under the stage, if any: the light is gone by then
    floorY: Dp? = null,
    // What the light fades to: the page, or the colour of the card the stage sits in
    edge: Color = RcTheme.colors.stageEdge,
    // The pet holds its pose for today's count: no idle moves, and a new count only changes the pose. The
    // block screen sits for minutes and must not redraw.
    still: Boolean = false,
    // False draws no light at all: the scene stands over whatever is behind the stage (the market page's pretend reel)
    light: Boolean = true,
    // Every rise in count is a hit, the first one after the scene appears too, and a death plays where it happens.
    // The market and a scene's page set it: their count starts known and only Throw one moves it, so nothing has to
    // catch up. Their throws aren't spaced out as over reels, so every tap throws (as the builder's Throw does).
    everyRiseHits: Boolean = false,
    // Home's: hops, squashes when a throw lands, hides while the pet flies to another screen, and hands over a picture
    motion: StageMotion? = null,
    // A scene's page: how high the pet hops right now, in dp, read while drawing (its market question)
    hop: (() -> Float)? = null,
) {
    val c = RcTheme.colors
    val pool = if (dead) c.stageCold else c.stagePool
    val stops = spotlight(pool, edge, c.isDark)
    val density = LocalDensity.current
    val petYPx = with(density) { petY.toPx() }
    val petPx = with(density) { petSize.toPx() }
    val floorPx = floorY?.let { with(density) { it.toPx() } }
    val floorFadePx = with(density) { FLOOR_FADE_DP.dp.toPx() }
    BoxWithConstraints(
        modifier
            .then(
                if (motion == null) Modifier
                else Modifier.onGloballyPositioned { coords ->
                    val at = coords.positionInRoot()
                    val left = at.x + (coords.size.width - petPx) / 2f
                    val top = at.y + petYPx - petPx / 2f
                    motion.bounds = Rect(left, top, left + petPx, top + petPx)
                },
            )
            .drawBehind {
                if (!light) return@drawBehind
                val centre = Offset(size.width / 2, petYPx + spotDrop(petPx, dead))
                val radius = spotRadius(petPx, size.width, c.isDark)
                drawRect(Brush.radialGradient(colorStops = stops, center = centre, radius = radius))
                // Whatever is left of the light fades to the page before the floor, so a card there never cuts it
                if (floorPx != null) {
                    drawRect(
                        Brush.verticalGradient(
                            0f to edge.copy(alpha = 0f),
                            1f to edge,
                            startY = floorPx - floorFadePx,
                            endY = floorPx,
                        ),
                    )
                }
            },
    ) {
        val sizePx = with(density) { petSize.roundToPx() }.coerceAtLeast(1)
        if (!LocalInspectionMode.current) {
            StagePlayerView(prepare, count, limit, petYPx, sizePx, constraints.maxWidth, constraints.maxHeight, still, everyRiseHits, motion, hop)
        }
        // TalkBack finds the pet where it stands, not as the whole screen. It comes after the player's view,
        // which would otherwise cover it and hide it from accessibility.
        Box(
            Modifier
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(Constraints.fixed(sizePx, sizePx))
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        placeable.place(((constraints.maxWidth - sizePx) / 2f).roundToInt(), (petYPx - sizePx / 2f).roundToInt())
                    }
                }
                .semantics { contentDescription = description },
        )
    }
}

// The scene itself, played in the overlay's own views
@Composable
private fun StagePlayerView(
    prepare: suspend (Int) -> PreparedScene?,
    count: Int,
    limit: Int,
    petYPx: Float,
    sizePx: Int,
    stageW: Int,
    stageH: Int,
    still: Boolean,
    everyRiseHits: Boolean,
    motion: StageMotion?,
    hop: (() -> Float)?,
) {
    val marginPx = SceneOverlay.MARGIN_DP * LocalDensity.current.density
    val host = hostRect(stageW, stageH, petYPx, sizePx, marginPx)
    val player = remember { StagePlayer(still, everyRiseHits) }
    val scope = rememberCoroutineScope()
    val motionOn = rememberMotionOn()
    val hostNow by rememberUpdatedState(host)
    val sizeNow by rememberUpdatedState(sizePx)
    DisposableEffect(motion) {
        if (motion != null) {
            // The pet's square in the host: MARGIN_DP in from its left, at TARGET_Y of its height
            motion.capture = { player.capture(marginPx.roundToInt(), (hostNow.height * SceneOverlay.TARGET_Y).roundToInt(), sizeNow) }
            player.onLand = { if (motionOn) scope.launch { motion.squash() } }
            player.onShown = { motion.shown = true }
        }
        onDispose {
            motion?.capture = null
            motion?.shown = false
        }
    }
    DisposableEffect(Unit) { onDispose(player::release) }
    // A new prepare (another scene was picked) or a new size builds the scene again. Scenes.prepare already
    // falls back to the cat for a missing or broken pack; if even that failed, the light shows alone.
    LaunchedEffect(prepare, sizePx) {
        prepare(sizePx)?.let { player.setScene(it, sizePx) }
    }
    // Off screen nothing plays: the built-in scenes' idle moves would keep running behind other apps
    LifecycleStartEffect(Unit) {
        player.resume()
        onStopOrDispose { player.pause() }
    }
    SideEffect { player.update(count, limit) }
    // Squash and hop pivot on the pet's feet
    val pivot = TransformOrigin(
        (marginPx + sizePx / 2f) / host.width.coerceAtLeast(1),
        (host.height * SceneOverlay.TARGET_Y + sizePx) / host.height.coerceAtLeast(1),
    )
    AndroidView(
        factory = player::attach,
        modifier = Modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(Constraints.fixed(host.width, host.height))
                layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(host.left, host.top) }
            }
            .then(
                if (motion == null && hop == null) Modifier
                else Modifier.graphicsLayer {
                    val q = motion?.squashValue ?: 0f
                    transformOrigin = pivot
                    scaleX = 1f - SQUASH_X * q
                    scaleY = 1f - SQUASH_Y * q
                    translationY = (SQUASH_DROP_DP * q - (motion?.hopValue ?: 0f) - (hop?.invoke() ?: 0f)) * density
                    alpha = if (motion != null && (motion.hidden || motion.hide())) 0f else 1f
                },
            ),
    )
}

/**
 * Home's stage, beyond the scene itself (owner's picks, 2026-11-10): the pet hops after a saved limit, squashes and
 * springs back when a throw lands, and hides while it flies to Scenes and back. [bounds] is where the pet stands, in
 * root pixels; [snapshot] draws it as it is now.
 */
@Stable
class StageMotion {
    private val hop = Animatable(0f)
    private val squashing = Animatable(0f)
    internal val hopValue: Float get() = hop.value
    internal val squashValue: Float get() = squashing.value
    var hidden by mutableStateOf(false)
    // Read while drawing, so a flight can hide the pet without recomposing Home
    var hide: () -> Boolean = { false }
    var bounds: Rect? by mutableStateOf(null)
        internal set
    // The player has shown the scene since the stage came on screen
    var shown by mutableStateOf(false)
        internal set
    internal var capture: (() -> Bitmap?)? = null

    fun snapshot(): Bitmap? = capture?.invoke()

    // One small hop: up 12 dp, then down on a bouncy spring
    suspend fun hop() {
        hop.animateTo(HOP_DP, tween(180, easing = FastOutSlowInEasing))
        hop.animateTo(0f, RcMotion.bouncy())
    }

    // Squashes into the hit and springs back past still, like jelly
    internal suspend fun squash() {
        squashing.animateTo(1f, tween(110, easing = FastOutSlowInEasing))
        squashing.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = 500f))
    }
}

// Where the overlay's host goes so the pet lands centred at petY. The overlay puts its widget MARGIN_DP in
// from the host's left and at TARGET_Y of its height, so the host starts just left of the pet and runs to the
// stage's right and bottom edges (shots fly in from there); it can start above the stage.
internal class HostRect(val left: Int, val top: Int, val width: Int, val height: Int)

internal fun hostRect(stageW: Int, stageH: Int, petY: Float, sizePx: Int, marginPx: Float): HostRect {
    val left = (stageW / 2f - sizePx / 2f - marginPx).roundToInt()
    val petTop = petY - sizePx / 2f
    val height = ((stageH - petTop) / (1 - SceneOverlay.TARGET_Y)).roundToInt().coerceAtLeast(1)
    return HostRect(left, stageH - height, (stageW - left).coerceAtLeast(1), height)
}

// How far below the pet's middle the light centres, as the mockup has it
internal fun spotDrop(petPx: Float, dead: Boolean): Float = petPx * if (dead) DEAD_SPOT_DROP else SPOT_DROP

// The light's radius: it follows the pet and always ends inside the stage's width
internal fun spotRadius(petPx: Float, widthPx: Float, dark: Boolean): Float =
    if (dark) minOf(petPx * DARK_SPOT, widthPx * DARK_SPOT_MAX) else minOf(petPx * LIGHT_SPOT, widthPx * LIGHT_SPOT_MAX)

// The colour the light paints at a share of its radius. The gradient shader blends neighbouring stops
// channel by channel in sRGB, so this does too.
internal fun spotColorAt(stops: Array<Pair<Float, Color>>, fraction: Float): Color {
    val f = fraction.coerceIn(0f, 1f)
    val i = stops.indexOfFirst { it.first >= f }.coerceAtLeast(1)
    val (f0, c0) = stops[i - 1]
    val (f1, c1) = stops[i]
    val t = if (f1 > f0) (f - f0) / (f1 - f0) else 1f
    return Color(
        red = c0.red + (c1.red - c0.red) * t,
        green = c0.green + (c1.green - c0.green) * t,
        blue = c0.blue + (c1.blue - c0.blue) * t,
    )
}

// Light: flat across the victim's footprint so its art stands clear of the pool, then an eased fall to the
// page with no visible rim. Dark: the pool is dimmer, so it eases from the centre. The share of the radius
// that stays flat, and the eased stops after it.
internal fun spotlight(pool: Color, edge: Color, dark: Boolean): Array<Pair<Float, Color>> {
    val flat = if (dark) 0f else LIGHT_FLAT
    val fall = (1..SPOT_STEPS).map { i ->
        val t = i / SPOT_STEPS.toFloat()
        // Smoothstep: no step where the flat part ends, and the tail thins out instead of ending in a ring
        val eased = t * t * (3 - 2 * t)
        (flat + (1 - flat) * t) to lerp(pool, edge, eased)
    }
    return (listOf(0f to pool, flat to pool) + fall).toTypedArray()
}

// Owns the stage's scene player, like the builder's preview. The player is made once the host is laid out
// (views added during layout are never measured), and again for each new scene or host size.
// Only a count seen going up on screen is a hit: the first change after the player is made or comes back
// on screen only shows (a cold start reads 0 before today's count arrives; reels counted in the reel apps
// played there).
private class StagePlayer(private val still: Boolean, private val everyRiseHits: Boolean) {
    // A throw landed on the pet; the scene was shown (Home's flight waits for it)
    var onLand: (() -> Unit)? = null
    var onShown: (() -> Unit)? = null
    private var layout: FrameLayout? = null
    private var laidOut = false
    private var scene: PreparedScene? = null
    private var sizePx = 1
    private var overlay: ScenePlayer? = null
    private var visible = true
    private var rebase = true
    private var startPending = false
    private var count = 0
    private var limit = 1
    // What the player shows now
    private var shownCount = -1
    private var shownLimit = -1

    fun attach(context: Context): FrameLayout = FrameLayout(context).also {
        it.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        layout = it
        it.addOnLayoutChangeListener { _, l, t, r, b, oldL, oldT, oldR, oldB ->
            if (r - l != oldR - oldL || b - t != oldB - oldT) {
                laidOut = true
                startSoon()
            }
        }
    }

    fun setScene(prepared: PreparedScene, sizePx: Int) {
        scene = prepared
        this.sizePx = sizePx
        start()
    }

    fun update(count: Int, limit: Int) {
        this.count = count
        this.limit = limit
        val o = overlay ?: return
        if (!visible || (count == shownCount && limit == shownLimit)) return
        // Died off screen (or before today's count arrived): a fresh view starts dead, with no death replayed
        if (rebase && !everyRiseHits && diesOffScreen()) return startSoon()
        if (!still && count > shownCount && (!rebase || everyRiseHits)) o.hit(count, limit, Motion.FULL, spaced = !everyRiseHits) else o.show(count, limit)
        rebase = false
        shownCount = count
        shownLimit = limit
    }

    fun resume() {
        if (visible) return
        visible = true
        val o = overlay ?: return
        // The pet died in the reel apps: showing the old view would play its death again
        if (diesOffScreen()) startSoon() else show(o)
    }

    fun pause() {
        visible = false
        overlay?.hide()
    }

    fun release() {
        overlay?.release()
        overlay = null
        layout = null
    }

    // After this frame's layout, once however many asked: a death seen late also lifts the pet, which moves
    // and resizes the host, so one fresh player at the new place instead of one at each
    private fun startSoon() {
        val layout = layout ?: return
        if (startPending) return
        startPending = true
        layout.post {
            startPending = false
            start()
        }
    }

    private fun start() {
        val layout = layout ?: return
        val scene = scene ?: return
        if (!laidOut) return
        overlay?.release()
        overlay = scene.player(layout.context, LayoutHost(layout), sizePx, motion = { if (still) Motion.OFF else Motion.FULL }, alwaysOn = false)
            .also {
                it.onCount = { _, _, animated -> if (animated) onLand?.invoke() }
                if (visible) show(it)
            }
        // Drawn on the next frame
        layout.post { onShown?.invoke() }
    }

    // The pet's square as it is drawn now, with nothing behind it. The scenes draw software bitmaps, so a plain
    // canvas can take them.
    fun capture(x: Int, y: Int, size: Int): Bitmap? {
        val layout = layout ?: return null
        if (overlay == null || layout.width == 0 || size <= 0) return null
        return runCatching {
            Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bitmap ->
                val canvas = Canvas(bitmap)
                canvas.translate(-x.toFloat(), -y.toFloat())
                layout.draw(canvas)
            }
        }.getOrNull()
    }

    // Shown alive, and dead now
    private fun diesOffScreen(): Boolean =
        shownCount >= 0 && shownCount < shownLimit.coerceAtLeast(1) && count >= limit.coerceAtLeast(1)

    private fun show(player: ScenePlayer) {
        player.show(count, limit)
        shownCount = count
        shownLimit = limit
        rebase = true
    }
}

// The spotlight, as in the mockup (a 236 dp pet in a light that is gone at 175 dp light, 230 dp dark): its
// radius as a share of the pet's size, never past a share of the stage's width; how far below the pet's
// middle it centres; how much of it stays flat in light; and its eased stops
private const val LIGHT_SPOT = 0.74f
private const val LIGHT_SPOT_MAX = 0.46f
private const val DARK_SPOT = 0.97f
private const val DARK_SPOT_MAX = 0.62f
private const val SPOT_DROP = 0.1f
// Dead poses lie low in their box
private const val DEAD_SPOT_DROP = 0.18f
private const val LIGHT_FLAT = 0.5f
private const val SPOT_STEPS = 8
// How far above the floor the light fades out
private const val FLOOR_FADE_DP = 56
// The squash as a throw lands: 6% narrower, 3% shorter, 5 dp down at its deepest; the hop's height
private const val SQUASH_X = 0.06f
private const val SQUASH_Y = 0.03f
private const val SQUASH_DROP_DP = 5f
private const val HOP_DP = 12f
