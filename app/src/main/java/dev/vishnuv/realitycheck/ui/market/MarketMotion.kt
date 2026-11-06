package dev.vishnuv.realitycheck.ui.market

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import dev.vishnuv.realitycheck.market.Listing
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// The walk-on, from the mockup's Motion section: the victim on stage tips out to the left (200 ms), the new one
// drops in with a squash (520 ms, starting 170 ms after the tap), and the floor pulses where it lands (460 ms,
// 230 ms after the tap). With animations off in system settings none of it runs.
// A tap on a tile flies instead of dropping: the tile's own picture lifts off, travels on a low arc to the stage's
// centre while it grows to the stage's size (460 ms), and lands with the drop's squash and the floor's pulse, so the
// eye follows the scene from the tray to the stage (the shop pattern of pet apps such as Finch).

// False when the phone has animations turned off in system settings: scenes then show stills and nothing flies
@Composable
internal fun rememberAnimationsOn(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f }
}

internal const val WALK_OUT_MS = 200
internal const val WALK_IN_MS = 520
internal const val WALK_IN_DELAY_MS = 170
internal const val POOL_PULSE_MS = 460
internal const val LANDING_MS = 230
internal const val FLIGHT_MS = 460
internal const val LAND_MS = 340
// How far the arc rises above the straight line at its middle
private const val FLIGHT_LIFT_DP = 36
// Where the landing starts in the drop's keyframes: the squash, without the fall
private const val LAND_FROM = 0.34f

// Keyframes of the drop-in as shares of its 520 ms: time, fall (as a share of the victim's height, 0 once landed),
// squash across and down, opacity. Straight lines between them.
private val DROP = arrayOf(
    floatArrayOf(0f, -0.58f, 0.92f, 1.08f, 0f),
    floatArrayOf(0.34f, 0f, 0.97f, 1.04f, 1f),
    floatArrayOf(0.50f, 0f, 1.10f, 0.86f, 1f),
    floatArrayOf(0.70f, 0f, 0.97f, 1.05f, 1f),
    floatArrayOf(0.86f, 0f, 1.015f, 0.985f, 1f),
    floatArrayOf(1f, 0f, 1f, 1f, 1f),
)

// The floor's pulse: time, width, height, opacity
private val PULSE = arrayOf(
    floatArrayOf(0f, 0.72f, 0.60f, 0.6f),
    floatArrayOf(0.55f, 1.14f, 1.12f, 0.8f),
    floatArrayOf(1f, 1f, 1f, 1f),
)

internal const val DROP_FALL = 1
internal const val DROP_SQUASH_X = 2
internal const val DROP_SQUASH_Y = 3
internal const val DROP_ALPHA = 4

internal const val PULSE_X = 1
internal const val PULSE_Y = 2
internal const val PULSE_ALPHA = 3

// One value of the drop-in at t (0 to 1). No allocation: it runs in a draw phase.
internal fun dropAt(t: Float, column: Int): Float = along(DROP, t, column)

internal fun pulseAt(t: Float, column: Int): Float = along(PULSE, t, column)

private fun along(keys: Array<FloatArray>, t: Float, column: Int): Float {
    val x = t.coerceIn(0f, 1f)
    for (i in 1 until keys.size) {
        val b = keys[i]
        if (x <= b[0]) {
            val a = keys[i - 1]
            val span = b[0] - a[0]
            val f = if (span <= 0f) 1f else (x - a[0]) / span
            return a[column] + (b[column] - a[column]) * f
        }
    }
    return keys.last()[column]
}

// The leaving victim at t: how far it has gone left (as a share of its width), its tilt in degrees and its opacity
internal fun tipOutAt(t: Float, column: Int): Float {
    val x = t.coerceIn(0f, 1f)
    return when (column) {
        0 -> -0.74f * x
        1 -> -11f * x
        else -> 1f - x
    }
}

// The landing at t (0 to 1): the drop's squash keyframes from touchdown on
internal fun landAt(t: Float, column: Int): Float = dropAt(LAND_FROM + (1f - LAND_FROM) * t.coerceIn(0f, 1f), column)

private val TipOutEasing = CubicBezierEasing(0.4f, 0f, 1f, 1f)
private val PulseEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
// Material's emphasized curve: quick to leave the tile, slow into the stage
private val FlightEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

// A tile's picture on its way to the stage: the listing, the picture, and where it left from in the flight layer
internal class Flight(val id: String, val image: ImageBitmap, val from: Rect)

// The flight between a tile and the stage. The stage's victim slot and the layer the picture is drawn in are kept as
// coordinates and read at draw time, so the target is followed while the stage grows back under it.
@Stable
internal class VictimFlight {
    var target: LayoutCoordinates? = null
    var layer: LayoutCoordinates? = null
    var current by mutableStateOf<Flight?>(null)
    val progress = Animatable(1f)

    // Called on a tap, before the selection changes: the picture leaves from where the tile shows it now
    fun launch(id: String, image: ImageBitmap, from: LayoutCoordinates) {
        val l = layer ?: return
        if (!from.isAttached || !l.isAttached || target?.isAttached != true) return
        current = Flight(id, image, l.localBoundingBoxOf(from, clipBounds = false))
    }

    fun targetRect(): Rect? {
        val l = layer ?: return null
        val t = target ?: return null
        if (!l.isAttached || !t.isAttached) return null
        return l.localBoundingBoxOf(t, clipBounds = false)
    }
}

// The picture in the air, drawn over the whole market (stage, tray and buttons). Draws nothing between flights.
@Composable
internal fun FlightLayer(flight: VictimFlight, modifier: Modifier = Modifier) {
    val lift = with(LocalDensity.current) { FLIGHT_LIFT_DP.dp.toPx() }
    Spacer(
        modifier
            .fillMaxSize()
            .onPlaced { flight.layer = it }
            .drawBehind {
                val f = flight.current ?: return@drawBehind
                val to = flight.targetRect() ?: return@drawBehind
                val t = flight.progress.value
                val box = lerp(f.from, to, FlightEasing.transform(t))
                // As ContentScale.Fit in the tile and on the stage: the whole picture, centred in its box
                val w = f.image.width.toFloat()
                val h = f.image.height.toFloat()
                if (w <= 0f || h <= 0f) return@drawBehind
                val scale = minOf(box.width / w, box.height / h)
                val dw = w * scale
                val dh = h * scale
                val left = box.left + (box.width - dw) / 2
                val top = box.top + (box.height - dh) / 2 - lift * sin(PI.toFloat() * t)
                drawImage(
                    f.image,
                    dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                    dstSize = IntSize(dw.roundToInt().coerceAtLeast(1), dh.roundToInt().coerceAtLeast(1)),
                    filterQuality = FilterQuality.Medium,
                )
            },
    )
}

// The victim of the selected listing as a picture, with the walk-on when it changes, and the floor's pulse under
// it. Fills the stage's scene box; the victim stands 60 dp above its floor, like the stage's own.
// shownLive: the live scene is playing over it, so the picture steps aside.
@Composable
internal fun WalkOnVictim(
    listing: Listing?,
    stage: Int,
    shownLive: Boolean,
    animate: Boolean,
    load: suspend (Listing, Int, Int) -> ImageBitmap?,
    // Any picture of this listing at this stage that is already in memory (a tile's), whatever its size
    peek: (Listing, Int) -> ImageBitmap?,
    modifier: Modifier = Modifier,
    // The floor under the victim; the page's pretend reel has none
    floor: Boolean = true,
    // The market's tile-to-stage flight; a listing that arrives by it lands instead of dropping
    flight: VictimFlight? = null,
) {
    val c = RcTheme.colors
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val px = with(density) { VICTIM_DP.dp.roundToPx() }
    val id = listing?.id
    // What stands now, what is tipping out, and how far along each is. 1 is "done" for both.
    var standing by remember { mutableStateOf<ImageBitmap?>(null) }
    var leaving by remember { mutableStateOf<ImageBitmap?>(null) }
    val out = remember { Animatable(1f) }
    val drop = remember { Animatable(1f) }
    val pulse = remember { Animatable(1f) }
    val land = remember { Animatable(1f) }
    // The listing the standing picture is of; a change of it starts the walk-on
    var standingId by remember { mutableStateOf(id) }
    var walk by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(id, stage, px) {
        if (id != standingId) {
            val old = standing
            val replacing = standingId != null
            standingId = id
            standing = null
            val flying = flight?.current?.takeIf { it.id == id }
            // A tile's picture flies in, from the first pick on: the old victim tips out as it comes
            if (animate && flight != null && flying != null) {
                walk?.cancel()
                leaving = old
                walk = scope.launch {
                    launch {
                        out.snapTo(0f)
                        out.animateTo(1f, tween(WALK_OUT_MS, easing = TipOutEasing))
                        leaving = null
                    }
                    try {
                        drop.snapTo(1f)
                        land.snapTo(1f)
                        flight.progress.snapTo(0f)
                        flight.progress.animateTo(1f, tween(FLIGHT_MS, easing = LinearEasing))
                    } finally {
                        if (flight.current === flying) flight.current = null
                    }
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    launch {
                        land.snapTo(0f)
                        land.animateTo(1f, tween(LAND_MS, easing = LinearEasing))
                    }
                    pulse.snapTo(0f)
                    pulse.animateTo(1f, tween(POOL_PULSE_MS, easing = PulseEasing))
                }
            } else if (animate && replacing) {
                // The first listing to stand just stands; only a victim taking another's place walks on
                walk?.cancel()
                leaving = old
                walk = scope.launch {
                    launch {
                        out.snapTo(0f)
                        out.animateTo(1f, tween(WALK_OUT_MS, easing = TipOutEasing))
                        leaving = null
                    }
                    launch {
                        drop.snapTo(0f)
                        delay(WALK_IN_DELAY_MS.toLong())
                        drop.animateTo(1f, tween(WALK_IN_MS, easing = LinearEasing))
                    }
                    launch {
                        delay(LANDING_MS.toLong())
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        pulse.snapTo(0f)
                        pulse.animateTo(1f, tween(POOL_PULSE_MS, easing = PulseEasing))
                    }
                }
            }
        }
        if (listing != null) {
            // The tile's picture stands in while the stage-size one comes, so the walk-on never brings nothing
            if (standing == null) peek(listing, stage)?.let { standing = it }
            load(listing, stage, px)?.let { standing = it }
        }
    }
    // The live scene takes over from the picture (the mockup fades it in over 140 ms)
    val cover by animateFloatAsState(if (shownLive) 0f else 1f, if (animate) tween(140) else snap(), label = "still")
    val pool = c.stageFloor
    val rim = c.stageFloorRim

    Box(modifier) {
        // The floor: 280 x 56 dp, 56 dp above the bottom
        if (floor) Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = FLOOR_BOTTOM_DP.dp)
                .width(POOL_W_DP.dp)
                .height(POOL_H_DP.dp)
                .graphicsLayer {
                    val t = pulse.value
                    scaleX = pulseAt(t, PULSE_X)
                    scaleY = pulseAt(t, PULSE_Y)
                    alpha = pulseAt(t, PULSE_ALPHA)
                }
                .drawBehind {
                    val brush = Brush.radialGradient(
                        0f to pool, 0.38f to pool, 0.7f to rim, 1f to Color.Transparent,
                        center = Offset(size.width / 2, size.width / 2),
                        radius = size.width / 2,
                    )
                    // A circle's gradient squashed to the ellipse
                    withTransform({ scale(1f, size.height / size.width, Offset(size.width / 2, 0f)) }) {
                        drawCircle(brush, radius = size.width / 2, center = Offset(size.width / 2, size.width / 2))
                    }
                },
        )
        leaving?.let { image ->
            Image(
                image,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = VICTIM_BOTTOM_DP.dp)
                    .size(VICTIM_DP.dp)
                    .graphicsLayer {
                        val t = out.value
                        translationX = tipOutAt(t, 0) * size.width
                        rotationZ = tipOutAt(t, 1)
                        alpha = tipOutAt(t, 2)
                    },
            )
        }
        standing?.let { image ->
            Image(
                image,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = VICTIM_BOTTOM_DP.dp)
                    .size(VICTIM_DP.dp)
                    .graphicsLayer {
                        val t = drop.value
                        val l = land.value
                        transformOrigin = TransformOrigin(0.5f, 1f)
                        translationY = dropAt(t, DROP_FALL) * size.height
                        scaleX = dropAt(t, DROP_SQUASH_X) * landAt(l, DROP_SQUASH_X)
                        scaleY = dropAt(t, DROP_SQUASH_Y) * landAt(l, DROP_SQUASH_Y)
                        // While the tile's picture is in the air it is the one shown
                        alpha = if (flight?.current != null) 0f else dropAt(t, DROP_ALPHA) * cover
                    },
            )
        }
        // Where a flight lands: the victim's own box
        if (flight != null) {
            Spacer(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = VICTIM_BOTTOM_DP.dp)
                    .size(VICTIM_DP.dp)
                    .onPlaced { flight.target = it },
            )
        }
    }
}

// The stage's measures, from the spec: a 430 dp stage, the victim 240 dp standing 60 dp above its floor
internal const val STAGE_FULL_DP = 430
internal const val VICTIM_DP = 240
internal const val VICTIM_BOTTOM_DP = 60
private const val FLOOR_BOTTOM_DP = 56
private const val POOL_W_DP = 280
private const val POOL_H_DP = 56
