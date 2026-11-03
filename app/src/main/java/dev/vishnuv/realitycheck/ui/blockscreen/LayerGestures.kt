package dev.vishnuv.realitycheck.ui.blockscreen

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import dev.vishnuv.realitycheck.blockscreen.Box
import dev.vishnuv.realitycheck.blockscreen.MAX_SCALE
import dev.vishnuv.realitycheck.blockscreen.MIN_SCALE
import dev.vishnuv.realitycheck.blockscreen.TextLayer
import dev.vishnuv.realitycheck.blockscreen.overBin
import dev.vishnuv.realitycheck.blockscreen.snap
import kotlin.math.cos
import kotlin.math.sin

/** Where things sit on the editor's canvas, in its px: the design's box, the bin and the ghost buttons' band. */
internal data class CanvasGeometry(
    val box: Box,
    val binCentre: Offset,
    val binRadius: Float,
    val ghostTop: Float,
    val ghostBottom: Float,
    // How far outside a layer a touch still picks it, so a small text is easy to grab
    val hitSlop: Float,
)

/**
 * The state of the layer under the fingers, shared by the gesture, the chrome (bin, guides, ghost) and each
 * layer's own look (lifted, over the bin, falling in).
 *
 * While a layer moves, its live values ([live]) are drawn only by the layer's own `graphicsLayer`, as the
 * way from the design's values to the live ones: a move, a scale, a turn. Nothing recomposes per touch event;
 * the design gets the move once, when the gesture ends. The effect only applies while the design still holds
 * the values the gesture began from ([origin]), so the frame in which the committed move arrives draws it
 * once, not twice; [forget] then drops the live values.
 *
 * [layerModifier] returns the same instance for a layer whose values haven't changed, so unmoved layers skip.
 */
@Stable
internal class LayerDrag {
    var movingId by mutableStateOf<String?>(null)
        private set
    var overBin by mutableStateOf(false)
        private set
    var snapX by mutableStateOf(false)
        private set
    var snapY by mutableStateOf(false)
        private set
    var overGhost by mutableStateOf(false)
        private set
    var droppingId by mutableStateOf<String?>(null)
        private set

    /** 1 at rest, 1.04 lifted. */
    val lift = Animatable(1f)
    /** 0 to 1 as a lifted layer goes over the bin. */
    val doom = Animatable(0f)
    /** 0 to 1 as a dropped layer falls into the bin. */
    val drop = Animatable(0f)

    // The moving layer's values now, and as the design had them when the gesture began. Read in draw only.
    private var live by mutableStateOf<TextLayer?>(null)
    private var origin: TextLayer? = null
    private var boxWidth = 1f
    private var boxHeight = 1f

    // The way to the bin's centre, in the dropped layer's own (rotated) frame
    private var dropShift = Offset.Zero
    private var canvas: LayoutCoordinates? = null
    // Where each layer is laid out (for hit tests), and where it shows, its effect included (for bounds)
    private val placed = HashMap<String, LayoutCoordinates>()
    private val shown = HashMap<String, LayoutCoordinates>()
    private val modifiers = HashMap<String, Pair<TextLayer, Modifier>>()

    // A cached instance per layer, not a modifier factory: the same object keeps unmoved layers skipped
    @Suppress("ModifierFactoryExtensionFunction")
    fun layerModifier(layer: TextLayer): Modifier {
        modifiers[layer.id]?.let { (was, modifier) -> if (was == layer) return modifier }
        val id = layer.id
        // Laid out before the effect's layer, so a lift or a fall never changes what a touch hits
        val modifier = Modifier.onPlaced { placed[id] = it }.graphicsLayer { effect(layer) }.onPlaced { shown[id] = it }
        modifiers[id] = layer to modifier
        return modifier
    }

    internal fun onCanvasPlaced(coordinates: LayoutCoordinates) {
        canvas = coordinates
    }

    /** The top layer under [at] (canvas px), [slop] px of grace around each; null on empty canvas. */
    fun hit(at: Offset, drawOrder: List<String>, slop: Float): String? {
        val canvas = canvas?.takeIf { it.isAttached } ?: return null
        for (id in drawOrder.asReversed()) {
            if (id == droppingId) continue
            val layer = placed[id]?.takeIf { it.isAttached } ?: continue
            val local = layer.localPositionOf(canvas, at)
            val size = layer.size
            if (local.x >= -slop && local.x <= size.width + slop && local.y >= -slop && local.y <= size.height + slop) return id
        }
        return null
    }

    /** Layer [id]'s bounds on the canvas as drawn: its rotation and any live move included. */
    fun bounds(id: String): Rect? {
        val canvas = canvas?.takeIf { it.isAttached } ?: return null
        val layer = shown[id]?.takeIf { it.isAttached } ?: return null
        return canvas.localBoundingBoxOf(layer, clipBounds = false)
    }

    internal fun start(layer: TextLayer, box: Box) {
        origin = layer
        boxWidth = box.width
        boxHeight = box.height
        live = layer
        movingId = layer.id
        overBin = false
        snapX = false
        snapY = false
        overGhost = false
    }

    internal fun move(layer: TextLayer) {
        live = layer
    }

    // Returns whether a snap guide just caught, for the haptic
    internal fun update(snappedX: Boolean, snappedY: Boolean, bin: Boolean, ghost: Boolean): Boolean {
        val caught = (snappedX && !snapX) || (snappedY && !snapY)
        snapX = snappedX
        snapY = snappedY
        overBin = bin
        overGhost = ghost
        return caught
    }

    // The live values stay until the design has them (see [forget])
    internal fun stop() {
        movingId = null
        overBin = false
        snapX = false
        snapY = false
        overGhost = false
    }

    /**
     * After a composition: once the design no longer holds the gesture's starting values (the move landed, or
     * the layer went to the bin), or the gesture didn't change anything, the live values are dropped.
     */
    fun forget(layers: List<TextLayer>) {
        if (movingId != null || droppingId != null) return
        val now = live ?: return
        val inDesign = layers.find { it.id == now.id }
        if (inDesign == null || inDesign != origin || now == origin) {
            live = null
            origin = null
        }
    }

    /** Starts layer [id]'s fall towards [binCentre]; the caller runs [drop] and then [dropped]. */
    fun dropping(id: String, binCentre: Offset) {
        val centre = bounds(id)?.center ?: binCentre
        val way = binCentre - centre
        // The effect's translation is inside the layer's laid-out rotation, so the way there is turned back by it
        val r = Math.toRadians(-(origin?.rotation ?: 0f).toDouble())
        dropShift = Offset(
            (way.x * cos(r) - way.y * sin(r)).toFloat(),
            (way.x * sin(r) + way.y * cos(r)).toFloat(),
        )
        droppingId = id
    }

    fun dropped() {
        droppingId = null
    }

    private fun GraphicsLayerScope.effect(laidOut: TextLayer) {
        val id = laidOut.id
        var tx = 0f
        var ty = 0f
        var s = 1f
        var turn = 0f
        var a = 1f
        val now = live
        if (now != null && now.id == id && laidOut == origin) {
            // From the laid-out values to the live ones. The move is in canvas px, and this layer sits inside the
            // laid-out rotation, so the move is turned back by it; scale and turn are around the layer's centre.
            val dx = (now.cx - laidOut.cx) * boxWidth
            val dy = (now.cy - laidOut.cy) * boxHeight
            val r = Math.toRadians(-laidOut.rotation.toDouble())
            tx = (dx * cos(r) - dy * sin(r)).toFloat()
            ty = (dx * sin(r) + dy * cos(r)).toFloat()
            s = now.scale / laidOut.scale
            turn = now.rotation - laidOut.rotation
        }
        when (id) {
            droppingId -> {
                val p = drop.value
                s *= 0.5f + (0.05f - 0.5f) * p
                a = 0.6f * (1f - p)
                tx += dropShift.x * p
                ty += dropShift.y * p
            }
            movingId -> {
                val d = doom.value
                s *= lift.value + (0.5f - lift.value) * d
                a = 1f - 0.4f * d
            }
        }
        scaleX = s
        scaleY = s
        rotationZ = turn
        alpha = a
        translationX = tx
        translationY = ty
    }
}

/**
 * The canvas's touch handling, in the WhatsApp model. One finger on a text drags it (past the touch slop);
 * two fingers pinch and twist the text under the first finger, or the selected text when the first finger
 * was on empty canvas, so a small text can be sized with the fingers around it. Pan moves the centre, zoom
 * multiplies the scale (clamped to [MIN_SCALE, MAX_SCALE]) and rotation adds degrees. A centre near the middle
 * snaps to it. One finger lifted over the bin drops the text there.
 *
 * A touch that stays within the slop is a tap: [onTap] gets the layer under it, or null. Every move goes to
 * the layer's own drawing (see [LayerDrag]); the gesture ends with [onEnd] and the layer's final values, or
 * [onDrop] over the bin.
 */
internal fun Modifier.layerGestures(
    drag: LayerDrag,
    geometry: () -> CanvasGeometry?,
    layers: () -> List<TextLayer>,
    selected: () -> String?,
    onTap: (hit: String?, at: Offset) -> Unit,
    onStart: (String) -> Unit,
    onEnd: (TextLayer) -> Unit,
    onDrop: (TextLayer) -> Unit,
    onSnap: () -> Unit,
    onBin: () -> Unit,
): Modifier = onPlaced { drag.onCanvasPlaced(it) }.pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        // Nothing to move yet, or a text is still falling into the bin
        val g = geometry() ?: return@awaitEachGesture
        if (drag.droppingId != null) return@awaitEachGesture
        val hit = drag.hit(down.position, layers().map { it.id }, g.hitSlop)
        var moving: TextLayer? = null
        var rawX = 0f
        var rawY = 0f
        var travelled = Offset.Zero
        var multi = false
        var finished = false
        try {
            while (true) {
                val event = awaitPointerEvent()
                val pressed = event.changes.filter { it.pressed }
                if (pressed.isEmpty()) break
                if (pressed.size > 1) multi = true
                var pan = event.calculatePan()
                if (moving == null) {
                    travelled += pan
                    val target = when {
                        pressed.size > 1 -> hit ?: selected()
                        travelled.getDistance() > viewConfiguration.touchSlop -> hit
                        else -> null
                    }
                    val layer = target?.let { id -> layers().find { it.id == id } } ?: continue
                    moving = layer
                    rawX = layer.cx
                    rawY = layer.cy
                    // The slop's travel counts too, so the text stays under the finger
                    if (pressed.size == 1) pan = travelled
                    drag.start(layer, g.box)
                    onStart(layer.id)
                }
                val m = moving
                rawX = (rawX + pan.x / g.box.width).coerceIn(0f, 1f)
                rawY = (rawY + pan.y / g.box.height).coerceIn(0f, 1f)
                val sx = snap(rawX)
                val sy = snap(rawY)
                val next = m.copy(
                    cx = sx ?: rawX,
                    cy = sy ?: rawY,
                    scale = (m.scale * event.calculateZoom()).coerceIn(MIN_SCALE, MAX_SCALE),
                    rotation = m.rotation + event.calculateRotation(),
                )
                moving = next
                drag.move(next)
                // Only a single finger drops into the bin; a pinch near it never does
                val finger = pressed.firstOrNull { it.id == down.id } ?: pressed.first()
                val bin = pressed.size == 1 && overBin(finger.position.x, finger.position.y, g.binCentre.x, g.binCentre.y, g.binRadius)
                val enteredBin = bin && !drag.overBin
                // Last frame's bounds: one frame behind, which a finger can't see
                val ghost = drag.bounds(next.id)?.let { it.bottom > g.ghostTop && it.top < g.ghostBottom } ?: false
                if (drag.update(sx != null, sy != null, bin, ghost)) onSnap()
                if (enteredBin) onBin()
                event.changes.forEach { if (it.positionChanged()) it.consume() }
            }
            finished = true
        } finally {
            // Also on cancellation (the screen left mid-gesture), so the move still lands as one undo step
            val m = moving
            if (m != null) {
                val dropped = finished && drag.overBin
                drag.stop()
                if (dropped) onDrop(m) else onEnd(m)
            }
        }
        if (moving == null && !multi && travelled.getDistance() <= viewConfiguration.touchSlop) onTap(hit, down.position)
    }
}
