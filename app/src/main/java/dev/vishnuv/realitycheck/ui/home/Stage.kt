package dev.vishnuv.realitycheck.ui.home

import android.content.Context
import android.view.View
import android.widget.FrameLayout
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import dev.vishnuv.realitycheck.overlay.LayoutHost
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.overlay.SceneOverlay
import dev.vishnuv.realitycheck.overlay.ScenePlayer
import dev.vishnuv.realitycheck.overlay.Scenes
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.scene.Motion
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// The home's stage: the live scene in a spotlight, played by the same overlay code that sits over the reel
// apps. The pet is petSize square, centred across the stage and petY down it; the spotlight is centred on it.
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
) {
    val c = RcTheme.colors
    val pool = if (dead) c.stageCold else c.stagePool
    val stops = spotlight(pool, c.stageEdge, c.isDark)
    val density = LocalDensity.current
    val petYPx = with(density) { petY.toPx() }
    BoxWithConstraints(
        modifier
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        colorStops = stops,
                        center = Offset(size.width / 2, petYPx),
                        radius = size.width * SPOT_RADIUS,
                    ),
                )
            }
            .semantics { contentDescription = description },
    ) {
        if (LocalInspectionMode.current) return@BoxWithConstraints
        val sizePx = with(density) { petSize.roundToPx() }.coerceAtLeast(1)
        val host = hostRect(constraints.maxWidth, constraints.maxHeight, petYPx, sizePx, SceneOverlay.MARGIN_DP * density.density)
        val context = LocalContext.current
        val player = remember { StagePlayer() }
        DisposableEffect(Unit) { onDispose(player::release) }
        // A new prepare (another scene was picked) or a new size builds the scene again
        LaunchedEffect(prepare, sizePx) {
            player.setScene(prepare(sizePx) ?: withContext(Dispatchers.IO) { defaultScene(context, sizePx) }, sizePx)
        }
        // Off screen nothing plays: the built-in scenes' idle moves would keep running behind other apps
        LifecycleStartEffect(Unit) {
            player.resume()
            onStopOrDispose { player.pause() }
        }
        SideEffect { player.update(count, limit) }
        AndroidView(
            factory = player::attach,
            modifier = Modifier.layout { measurable, constraints ->
                val placeable = measurable.measure(Constraints.fixed(host.width, host.height))
                layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(host.left, host.top) }
            },
        )
    }
}

// Where the overlay's host goes so the pet lands centred at petY. The overlay puts its widget MARGIN_DP in
// from the host's left and at TARGET_Y of its height, so the host starts just left of the pet and runs to the
// stage's right and bottom edges (shots fly in from there); it can start above the stage.
private class HostRect(val left: Int, val top: Int, val width: Int, val height: Int)

private fun hostRect(stageW: Int, stageH: Int, petY: Float, sizePx: Int, marginPx: Float): HostRect {
    val left = (stageW / 2f - sizePx / 2f - marginPx).roundToInt()
    val petTop = petY - sizePx / 2f
    val height = ((stageH - petTop) / (1 - SceneOverlay.TARGET_Y)).roundToInt().coerceAtLeast(1)
    return HostRect(left, stageH - height, (stageW - left).coerceAtLeast(1), height)
}

// Flat across the victim so its art stands clear of the pool, then fading to the page. In dark the pool is
// dimmer, so it fades from the centre.
private fun spotlight(pool: Color, edge: Color, dark: Boolean): Array<Pair<Float, Color>> {
    val mid = lerp(edge, pool, 0.55f)
    return if (dark) arrayOf(0f to pool, 0.42f to mid, 1f to edge)
    else arrayOf(0f to pool, 0.44f to pool, 0.58f to mid, 0.76f to edge)
}

// The cat, as Scenes.prepare falls back to; a built-in scene never reads the packs
private fun defaultScene(context: Context, sizePx: Int): PreparedScene =
    Scenes.prepare(context, SceneRef.DEFAULT, sizePx, PackStore(File(context.noBackupFilesDir, "packs")))

// Owns the stage's scene player, like the builder's preview. The player is made once the host is laid out
// (views added during layout are never measured), and again for each new scene or host size.
// Only a count seen going up on screen is a hit: the first change after the player is made or comes back
// on screen only shows (a cold start reads 0 before today's count arrives; reels counted in the reel apps
// played there).
private class StagePlayer {
    private var layout: FrameLayout? = null
    private var laidOut = false
    private var scene: PreparedScene? = null
    private var sizePx = 1
    private var overlay: ScenePlayer? = null
    private var visible = true
    private var rebase = true
    private var count = 0
    private var limit = 1
    // What the player shows now
    private var shownCount = -1
    private var shownLimit = -1

    fun attach(context: Context): FrameLayout = FrameLayout(context).also {
        it.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        layout = it
        it.addOnLayoutChangeListener { v, l, t, r, b, oldL, oldT, oldR, oldB ->
            if (r - l != oldR - oldL || b - t != oldB - oldT) v.post { laidOut = true; start() }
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
        if (count > shownCount && !rebase) o.hit(count, limit, Motion.FULL, spaced = true) else o.show(count, limit)
        rebase = false
        shownCount = count
        shownLimit = limit
    }

    fun resume() {
        if (visible) return
        visible = true
        overlay?.let { show(it) }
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

    private fun start() {
        val layout = layout ?: return
        val scene = scene ?: return
        if (!laidOut) return
        overlay?.release()
        overlay = scene.player(layout.context, LayoutHost(layout), sizePx, motion = { Motion.FULL }, alwaysOn = false)
            .also { if (visible) show(it) }
    }

    private fun show(player: ScenePlayer) {
        player.show(count, limit)
        shownCount = count
        shownLimit = limit
        rebase = true
    }
}

// The spotlight's radius as a share of the stage's width
private const val SPOT_RADIUS = 0.7f
