package dev.vishnuv.realitycheck.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.ui.components.RcMotion
import dev.vishnuv.realitycheck.ui.home.StageMotion
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

// The pet flies (owner's pick C for moving between screens, 2026-11-10). Screens fade in over the one they replace
// (MainActivity), and through Home's Scenes door the pet itself travels from Home's stage into its card on Scenes, on
// a bouncy spring, then back the same way. It starts as Home drew it and lands as the card draws it (healthy), the
// two pictures crossing over in flight. Only the scene in use, only that door and back, and only when both ends are
// known: anything else is the fade alone. With animations off nothing flies.
@Stable
class PetFlight {
    internal var flight by mutableStateOf<Flight?>(null)
        private set

    // The in-use card's pet on Scenes, in root pixels, while that card is the centred one
    private var card by mutableStateOf<Pair<SceneRef, Rect>?>(null)

    // The pet as Home drew it on the way out, for the way back
    private var home: Pair<SceneRef, ImageBitmap>? = null

    // What hides while its pet is in the air
    val hidesHome: Boolean get() = flight != null

    fun hidesCard(ref: SceneRef): Boolean = flight?.ref == ref

    fun cardAt(ref: SceneRef, bounds: Rect) {
        card = ref to bounds
    }

    fun cardGone(ref: SceneRef) {
        if (card?.first == ref) card = null
    }

    // Home's Scenes door: from the stage to the card. cardStill is the card's own picture of the scene, already drawn.
    fun toScenes(ref: SceneRef, stage: StageMotion, cardStill: ImageBitmap?, motion: Boolean) {
        flight = null
        if (!motion || cardStill == null) return
        val start = stage.bounds ?: return
        val drawn = stage.snapshot()?.asImageBitmap() ?: return
        home = ref to drawn
        flight = Flight(ref, drawn, cardStill, start) { card?.takeIf { it.first == ref }?.second }
    }

    // Back from Scenes to Home, when the centred card is the scene in use and Home's picture of it is kept
    fun toHome(ref: SceneRef, stage: StageMotion, cardStill: ImageBitmap?, motion: Boolean) {
        flight = null
        if (!motion || cardStill == null) return
        val (cardRef, start) = card ?: return
        val (homeRef, drawn) = home ?: return
        if (cardRef != ref || homeRef != ref) return
        flight = Flight(ref, cardStill, drawn, start, toHome = true) { stage.bounds }
    }

    internal fun land(f: Flight) {
        if (flight === f) flight = null
    }
}

internal class Flight(
    val ref: SceneRef,
    val from: ImageBitmap,
    val to: ImageBitmap,
    val start: Rect,
    val toHome: Boolean = false,
    // Where it lands, once that screen is laid out
    val end: () -> Rect?,
) {
    val progress = Animatable(0f)
}

/** The screens' flight; without MainActivity's (previews) nothing flies. */
val LocalPetFlight = staticCompositionLocalOf { PetFlight() }

/**
 * Draws the pet in the air, over every screen. It waits a moment for the far end to be laid out, flies, and on the
 * way home keeps the picture until Home's stage has drawn the scene ([homeShown]).
 */
@Composable
fun PetFlightLayer(petFlight: PetFlight, homeShown: () -> Boolean) {
    val f = petFlight.flight ?: return
    LaunchedEffect(f) {
        val end = withTimeoutOrNull(END_WAIT_MS) { snapshotFlow { f.end() }.filterNotNull().first() }
        if (end == null) {
            petFlight.land(f)
            return@LaunchedEffect
        }
        f.progress.animateTo(1f, RcMotion.bouncy())
        if (f.toHome) withTimeoutOrNull(HOLD_MS) { snapshotFlow { homeShown() }.first { it } }
        petFlight.land(f)
    }
    Canvas(Modifier.fillMaxSize().clearAndSetSemantics { }) {
        val p = f.progress.value
        val end = f.end()
        val at = if (end == null) f.start else lerp(f.start, end, p)
        val offset = IntOffset(at.left.roundToInt(), at.top.roundToInt())
        val size = IntSize(at.width.roundToInt().coerceAtLeast(1), at.height.roundToInt().coerceAtLeast(1))
        // The two pictures cross over in the middle of the flight
        val into = smooth(0.15f, 0.65f, p)
        val outOf = 1f - smooth(0.35f, 0.85f, p)
        if (outOf > 0f) drawImage(f.from, dstOffset = offset, dstSize = size, alpha = outOf)
        if (into > 0f) drawImage(f.to, dstOffset = offset, dstSize = size, alpha = into)
    }
}

private fun smooth(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

// How long the far end may take to be laid out before the pet doesn't fly; how long a landed pet waits for Home's stage
private const val END_WAIT_MS = 600L
private const val HOLD_MS = 900L
