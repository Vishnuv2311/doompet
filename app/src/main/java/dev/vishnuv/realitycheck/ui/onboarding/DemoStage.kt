package dev.vishnuv.realitycheck.ui.onboarding

import android.content.Context
import android.view.View
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.doOnLayout
import androidx.lifecycle.compose.LifecycleStartEffect
import dev.vishnuv.realitycheck.overlay.LayoutHost
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.overlay.SceneOverlay
import dev.vishnuv.realitycheck.overlay.ScenePlayer
import dev.vishnuv.realitycheck.scene.Motion
import dev.vishnuv.realitycheck.ui.home.spotDrop
import dev.vishnuv.realitycheck.ui.home.spotRadius
import dev.vishnuv.realitycheck.ui.home.spotlight
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlin.math.roundToInt

// How long the pet waits after it appears before it takes its first hit on its own
const val AUTO_THROW_MS = 1_000L

// What the demo shows after this many throws: it never reaches the limit, so the pet is never dead before
// a single real reel
fun demoCount(throws: Int, limit: Int): Int = throws.coerceIn(0, (limit - 1).coerceAtLeast(0))

// Whether one more throw would still leave the pet alive
fun canThrow(throws: Int, limit: Int): Boolean = throws >= 0 && throws < limit - 1

// Onboarding's stage: the scene in its live light, played by the same overlay code that sits over the reel
// apps. Unlike the home's Stage, every increase of throws lands as a hit; a build (first, after a rotation,
// or coming back on screen) only shows the count so far and never replays throws. The pet is petSize square,
// centred across the stage and petY down it. onReady is called once, when the first player has shown.
@Composable
fun DemoStage(
    prepare: suspend (Int) -> PreparedScene?,
    limit: Int,
    throws: Int,
    petSize: Dp,
    petY: Dp,
    description: String,
    modifier: Modifier = Modifier,
    onReady: () -> Unit = {},
) {
    val c = RcTheme.colors
    // Always the live light: the demo pet is never dead
    val stops = spotlight(c.stagePool, c.stageEdge, c.isDark)
    val density = LocalDensity.current
    val petYPx = with(density) { petY.toPx() }
    val petPx = with(density) { petSize.toPx() }
    BoxWithConstraints(
        modifier.drawBehind {
            val centre = Offset(size.width / 2, petYPx + spotDrop(petPx, dead = false))
            val radius = spotRadius(petPx, size.width, c.isDark)
            drawRect(Brush.radialGradient(colorStops = stops, center = centre, radius = radius))
        },
    ) {
        val sizePx = with(density) { petSize.roundToPx() }.coerceAtLeast(1)
        if (!LocalInspectionMode.current) {
            DemoPlayerView(prepare, limit, throws, petYPx, sizePx, constraints.maxWidth, constraints.maxHeight, onReady)
        }
        // TalkBack finds the pet where it stands. It comes after the player's view, which would otherwise
        // cover it and hide it from accessibility.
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

@Composable
private fun DemoPlayerView(
    prepare: suspend (Int) -> PreparedScene?,
    limit: Int,
    throws: Int,
    petYPx: Float,
    sizePx: Int,
    stageW: Int,
    stageH: Int,
    onReady: () -> Unit,
) {
    val host = hostRect(stageW, stageH, petYPx, sizePx, SceneOverlay.MARGIN_DP * LocalDensity.current.density)
    val ready by rememberUpdatedState(onReady)
    val player = remember { DemoPlayer { ready() } }
    DisposableEffect(Unit) { onDispose(player::release) }
    // A new prepare (another victim was picked) or a new size builds the scene again. If even the cat's
    // fallback failed, the light shows alone.
    LaunchedEffect(prepare, sizePx) {
        prepare(sizePx)?.let { player.setScene(it, sizePx) }
    }
    // Off screen nothing plays
    LifecycleStartEffect(Unit) {
        player.resume()
        onStopOrDispose { player.pause() }
    }
    SideEffect { player.update(throws, limit) }
    AndroidView(
        factory = player::attach,
        modifier = Modifier.layout { measurable, constraints ->
            val placeable = measurable.measure(Constraints.fixed(host.width, host.height))
            layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(host.left, host.top) }
        },
    )
}

// Where the overlay's host goes so the pet lands centred at petY: the same geometry as the home's stage.
// The overlay puts its widget MARGIN_DP in from the host's left and at TARGET_Y of its height, so the host
// starts just left of the pet and runs to the stage's right and bottom edges (shots fly in from there).
private class HostRect(val left: Int, val top: Int, val width: Int, val height: Int)

private fun hostRect(stageW: Int, stageH: Int, petY: Float, sizePx: Int, marginPx: Float): HostRect {
    val left = (stageW / 2f - sizePx / 2f - marginPx).roundToInt()
    val petTop = petY - sizePx / 2f
    val height = ((stageH - petTop) / (1 - SceneOverlay.TARGET_Y)).roundToInt().coerceAtLeast(1)
    return HostRect(left, stageH - height, (stageW - left).coerceAtLeast(1), height)
}

// Owns the demo's scene player, like the home's and the builder's. The player is made once the host is laid
// out (views added during layout are never measured), and again for each new scene or host size; a new one
// shows the count so far. Only an increase of throws seen while a player is started hits.
private class DemoPlayer(private val onReady: () -> Unit) {
    private var layout: FrameLayout? = null
    private var laidOut = false
    private var scene: PreparedScene? = null
    private var sizePx = 1
    private var overlay: ScenePlayer? = null
    private var visible = true
    private var startPending = false
    private var readyCalled = false
    private var throws = 0
    private var limit = 1
    // What the player shows now
    private var shownThrows = -1
    private var shownLimit = -1

    fun attach(context: Context): FrameLayout = FrameLayout(context).also {
        it.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        layout = it
        // After the layout pass: views added during it are never measured
        it.doOnLayout { laidOut = true; startSoon() }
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
        startSoon()
    }

    fun update(throws: Int, limit: Int) {
        this.throws = throws
        this.limit = limit
        val o = overlay ?: return
        // Off screen: coming back shows the count then
        if (!visible || (throws == shownThrows && limit == shownLimit)) return
        val count = demoCount(throws, limit)
        if (throws > shownThrows) o.hit(count, limit, Motion.FULL, spaced = false) else o.show(count, limit)
        shownThrows = throws
        shownLimit = limit
    }

    fun resume() {
        if (visible) return
        visible = true
        overlay?.let(::show)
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
        overlay = scene.player(layout.context, LayoutHost(layout), sizePx, motion = { Motion.FULL }, alwaysOn = false)
            .also {
                if (visible) show(it)
                if (!readyCalled) {
                    readyCalled = true
                    onReady()
                }
            }
    }

    private fun show(player: ScenePlayer) {
        val count = demoCount(throws, limit)
        player.show(count, limit)
        shownThrows = throws
        shownLimit = limit
    }
}
