package dev.vishnuv.realitycheck.doomscroll.service

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.draw.clipToBounds
import android.content.res.Resources
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.PI
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.IntSize
import dev.vishnuv.realitycheck.doomscroll.Weapon
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.LottieComposition
import com.airbnb.lottie.RenderMode
import com.airbnb.lottie.compose.LottieAnimatable
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieAnimatable
import com.airbnb.lottie.compose.rememberLottieComposition
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.doomscroll.Animal
import dev.vishnuv.realitycheck.doomscroll.AnimalMarkers
import dev.vishnuv.realitycheck.doomscroll.AnimalState
import dev.vishnuv.realitycheck.doomscroll.StuckArrow
import dev.vishnuv.realitycheck.doomscroll.StuckArrowPoints
import dev.vishnuv.realitycheck.doomscroll.stuckArrows
import kotlin.math.roundToInt

private const val JOLT_MS = 240
private const val WEAPON_FADE_MS = 90
private const val MUZZLE_PUFF_MS = 110
private const val IMPACT_PUFF_MS = 130

// One-shot reaction to play; id changes for every impact so the same reaction can replay.
// The weapon sets how hard the knock-back and crouch are.
data class ReactionEvent(
    val id: Long,
    val reaction: Reaction,
    val pushX: Float = 0f,
    val pushY: Float = 0f,
    val weapon: Weapon = Weapon.BOW,
)

@Composable
fun AnimalOverlayContent(
    animal: Animal,
    state: AnimalState,
    reaction: ReactionEvent?,
    modifier: Modifier = Modifier,
    // Horizontal heading of an incoming shot (-1..1) while the pet braces for it
    incoming: Float? = null,
    // Reels counted today; once dead, every one of them stays in the body as an arrow
    stuckCount: Int = 0,
    // Today's reel count, shown in a small tag under a dead pet; null hides it
    count: Int? = null,
) {
    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(animal.lottieRes))
    val animatable = rememberLottieAnimatable()
    val jolt = remember { Animatable(0f) }
    // Knocked along the shot's direction and crouched, then a slower recovery without overshoot
    val push = remember { Animatable(0f) }
    val afraid = incoming != null && !state.dead
    // Afraid: panic (wide eyes, gasp, ears back, paws up) while a shot flies in; back to normal on impact.
    // A pet already lying hurt keeps its pose and only cowers below
    val idle = AnimalMarkers.pose(state, incoming = afraid)
    val brace = remember { Animatable(0f) }
    val braceSide = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(afraid) {
        if (afraid) braceSide.floatValue = incoming ?: 0f
        brace.animateTo(if (afraid) 1f else 0f, tween(if (afraid) 140 else 220))
    }
    val currentIdle by rememberUpdatedState(idle)
    // A reaction plays once: not again when the animal or its composition changes
    var playedId by remember { mutableStateOf<Long?>(null) }
    var playingId by remember { mutableStateOf<Long?>(null) }
    // Both effects below drive the same animatable. Its snapTo calls finish at once, so they never cancel
    // each other: without this, an old idle loop kept running beside the afraid one and the two poses
    // alternated every frame. Whoever plays last cancels the one before
    val driver = remember { MutatorMutex() }

    // playMarker steps through a marker's whole span frame by frame
    LaunchedEffect(composition, reaction?.id) {
        val c = composition ?: return@LaunchedEffect
        // A hit shows no pain face: the panic before it is the expression, the impact is only the
        // knock-back and crouch below. Only death plays a one-shot.
        val marker = when (reaction?.reaction) {
            Reaction.DEATH -> AnimalMarkers.DEATH
            Reaction.HIT, Reaction.JOLT, null -> null
        }
        if (reaction != null && marker != null && reaction.id != playedId) {
            playedId = reaction.id
            playingId = reaction.id
            try {
                driver.mutate { animatable.playMarker(c, marker, loop = false) }
            } finally {
                if (playingId == reaction.id) playingId = null
            }
        }
        driver.mutate { animatable.playIdle(c, currentIdle) }
    }
    // A new health stage changes the idle loop, but never cuts a hit or the death sequence short
    LaunchedEffect(composition, idle) {
        val c = composition ?: return@LaunchedEffect
        if (playingId != null) return@LaunchedEffect
        driver.mutate { animatable.playIdle(c, idle) }
    }
    val style = weaponStyle(reaction?.weapon ?: Weapon.BOW)
    LaunchedEffect(reaction?.id) {
        if (reaction == null) return@LaunchedEffect
        // From wherever the last impact left it, so rapid fire never snaps back first
        push.animateTo(1f, tween(style.recoilMs))
        push.animateTo(0f, tween(style.recoverMs))
    }
    // A dead pet still visibly takes every hit, so the shots keep drawing attention: a quick shake on
    // top of the knock-back and flop below
    LaunchedEffect(reaction?.id) {
        if (reaction?.reaction != Reaction.JOLT) return@LaunchedEffect
        for (target in listOf(7f, -7f, 4f, -2f, 0f)) jolt.animateTo(target, tween(JOLT_MS / 5))
    }

    val life = rememberPetLife(lifeStyle(state.stage, state.dead), busy = { playingId != null })

    // Only on the finished dead pose: the points are measured on it, not on the dying frames
    val showStuck = state.dead && playingId == null && stuckCount > 0
    val stuckAlpha = remember { Animatable(0f) }
    LaunchedEffect(showStuck) { stuckAlpha.animateTo(if (showStuck) 1f else 0f, tween(if (showStuck) STUCK_FADE_MS else 0)) }
    val stuck = remember(animal, stuckCount) { stuckArrows(StuckArrowPoints.of(animal), stuckCount) }

    val density = LocalDensity.current
    Box(modifier) {
        LottieAnimation(
            composition = composition,
            progress = { animatable.progress },
            // AUTOMATIC picks software for more than four masks, and each pet masks five atlas poses: every
            // frame was then rasterized on the main thread
            renderMode = RenderMode.HARDWARE,
            modifier = Modifier
                .fillMaxSize()
                // Moved in the draw phase, not with offset or a graphicsLayer: those count as layout changes, and
                // with any accessibility service on (ours included) every breath would send events
                .drawWithContent {
                    // Crouch: flatten from the paws, widening a little, so the pet stays grounded and inside its window
                    // A dead body flops flatter than a living one crouches
                    val squash = (if (reaction?.reaction == Reaction.JOLT) DEAD_FLOP else style.squash) * push.value
                    val breath = life.breath()
                    // Cower: sink a little and lean away from the incoming side; the panic art is the expression
                    val b = brace.value
                    val pivot = Offset(size.width * 0.5f, size.height * PAW_LINE)
                    withTransform({
                        translate(
                            left = with(density) { jolt.value.dp.toPx() } + (reaction?.pushX ?: 0f) * push.value,
                            top = (reaction?.pushY ?: 0f) * push.value - life.hop.value * size.height,
                        )
                        rotate(life.sway() + life.tilt.value + LEAN_AWAY_DEGREES * braceSide.floatValue * b, pivot)
                        scale(
                            scaleX = (1f + squash * 0.4f) * (1f - breath * 0.35f + life.squash.value * 0.5f) * life.facing.value,
                            scaleY = (1f - squash) * (1f + breath - life.squash.value) * (1f - COWER * b),
                            pivot = pivot,
                        )
                    }) {
                        this@drawWithContent.drawContent()
                        // Inside the transform, so the arrows jolt with the body
                        if (stuckAlpha.value > 0f) drawStuckArrows(stuck, stuckAlpha.value)
                    }
                }
                // The masked atlas is costly to draw; cached offscreen, it is redrawn only when the Lottie frame
                // changes, while breathing, sway and hops above just move the cached image
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
        )
        // After death has played: today's reels in a small tag inside the window, under the body
        if (count != null && state.dead && playingId == null) DeadCountTag(count, Modifier.align(Alignment.BottomCenter))
    }
}

// The dead span has no motion at all, so it is shown as one still frame instead of being redrawn in a loop
private suspend fun LottieAnimatable.playIdle(c: LottieComposition, marker: String) {
    if (marker == AnimalMarkers.DEAD) {
        val dead = c.getMarker(marker) ?: return
        snapTo(c, progress = c.getProgressForFrame(dead.startFrame + dead.durationFrames / 2))
        return
    }
    if (marker == AnimalMarkers.AFRAID) return playMarker(c, marker, loop = true)
    // An idle loop only breathes and leans by a pixel or two (PetLife does the visible motion), yet every
    // Lottie frame redraws the masked atlas. So idles skip frames and step on the pets' shared tick, in
    // the same redraw as the breathing instead of one of their own
    val idle = c.getMarker(marker) ?: return
    val frames = markerFrames(idle.startFrame, idle.durationFrames, IDLE_FRAME_STRIDE)
    while (true) {
        for (frame in frames) {
            snapTo(c, progress = c.getProgressForFrame(frame))
            repeat(IDLE_TICKS_PER_FRAME) { awaitPetTick() }
        }
    }
}

// Steps through a marker's own frames at the composition's 30 fps rather than every display frame
private suspend fun LottieAnimatable.playMarker(c: LottieComposition, name: String, loop: Boolean) {
    val marker = c.getMarker(name) ?: return
    val frames = markerFrames(marker.startFrame, marker.durationFrames)
    val frameMs = 1000.0 / c.frameRate
    do {
        val start = SystemClock.uptimeMillis()
        frames.forEachIndexed { i, frame ->
            snapTo(c, progress = c.getProgressForFrame(frame))
            delay(((i + 1) * frameMs).toLong() - (SystemClock.uptimeMillis() - start))
        }
    } while (loop)
}

@Composable
private fun DeadCountTag(count: Int, modifier: Modifier = Modifier) {
    val digits = count.toString()
    Row(
        modifier
            .background(Color(0xCC2B2B3A), RoundedCornerShape(50))
            .padding(horizontal = 7.dp, vertical = 1.dp)
            .clipToBounds(),
    ) {
        // Keyed by place value (ones, tens, ...) so a new leading digit doesn't shift the others
        digits.forEachIndexed { i, digit ->
            key(digits.length - i) { RollingDigit(digit) }
        }
    }
}

// Odometer digit: the old value rolls up out of view as the new one rolls in from below
@Composable
private fun RollingDigit(digit: Char) {
    AnimatedContent(
        targetState = digit,
        transitionSpec = {
            (slideInVertically(tween(DIGIT_ROLL_MS)) { it } togetherWith slideOutVertically(tween(DIGIT_ROLL_MS)) { -it })
                .using(SizeTransform(clip = true))
        },
        label = "digit",
    ) {
        Text(it.toString(), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

private const val DIGIT_ROLL_MS = 260

private const val STUCK_FADE_MS = 400
// Visible tail length as a fraction of the pet frame; the head is buried
private const val STUCK_LENGTH = 0.11f
private val ShaftColor = Color(0xFF9B7455)
private val FletchingColor = Color(0xFFC96570)
private val OutlineColor = Color(0xFF39414C)

// The flying arrow's art (res/raw/arrow.json), tail half only: units are that drawing's, shaft centre
// at x = 0, entry point at y = 0 and the tail end 148 units out along -y
private val VANES = listOf(
    listOf(-4f to -94f, -30f to -114f, -30f to -148f, -4f to -128f),
    listOf(4f to -94f, 30f to -114f, 30f to -148f, 4f to -128f),
)

private fun DrawScope.drawStuckArrows(arrows: List<StuckArrow>, alpha: Float) {
    // The pet's Lottie frame is square and fitted, centred, into this box
    val frame = minOf(size.width, size.height)
    val left = (size.width - frame) / 2
    val top = (size.height - frame) / 2
    val k = frame * STUCK_LENGTH / 148f
    val outline = Stroke(width = 3f * k)
    for (arrow in arrows) {
        val ex = left + arrow.x * frame
        val ey = top + arrow.y * frame
        rotate(arrow.rotation, Offset(ex, ey)) {
            val shaftTop = Offset(ex - 6f * k, ey - 125f * k)
            val shaftSize = Size(12f * k, 125f * k)
            drawRect(ShaftColor, shaftTop, shaftSize, alpha)
            drawRect(OutlineColor, shaftTop, shaftSize, alpha, style = outline)
            for (vane in VANES) {
                val path = Path().apply {
                    vane.forEachIndexed { i, (vx, vy) -> if (i == 0) moveTo(ex + vx * k, ey + vy * k) else lineTo(ex + vx * k, ey + vy * k) }
                    close()
                }
                drawPath(path, FletchingColor, alpha)
                drawPath(path, OutlineColor, alpha, style = outline)
            }
        }
    }
}

// Procedural life layered on the illustrated poses: breathing, a slow weight shift, and now and then
// one small action. It all reads in the draw phase, so it never recomposes the pet.
private class PetLife {
    val hop = Animatable(0f)
    val tilt = Animatable(0f)
    // Positive flattens, negative stretches up
    val squash = Animatable(0f)
    // 1 faces the way it was drawn, -1 turned around
    val facing = Animatable(1f)
    var clockMs by mutableLongStateOf(0L)
    var style: LifeStyle? = null

    fun breath(): Float {
        val s = style ?: return 0f
        return s.breathAmount * (1f - cos(2 * PI * clockMs / s.breathPeriodMs).toFloat()) / 2f
    }

    fun sway(): Float {
        val s = style ?: return 0f
        return s.swayDegrees * sin(2 * PI * clockMs / s.swayPeriodMs).toFloat()
    }
}

@Composable
private fun rememberPetLife(style: LifeStyle?, busy: () -> Boolean): PetLife {
    val life = remember { PetLife() }
    life.style = style
    val currentBusy by rememberUpdatedState(busy)
    LaunchedEffect(style == null) {
        if (style == null) {
            // Dead: completely still
            life.hop.snapTo(0f)
            life.tilt.snapTo(0f)
            life.squash.snapTo(0f)
            return@LaunchedEffect
        }
        // Stepped at about 15 fps: breathing and sway move well under a pixel per step, and following every
        // display frame redrew the overlay up to 120 times a second for as long as the pet lived
        while (true) {
            life.clockMs = SystemClock.uptimeMillis()
            awaitPetTick()
        }
    }
    LaunchedEffect(style) {
        val s = style ?: return@LaunchedEffect
        // Hops and turns are quick, but at the display's 120 Hz each one redrew the pet about 90 times
        withContext(SteppedFrameClock(coroutineContext[MonotonicFrameClock]!!, ACTION_FRAME_MS)) {
            while (true) {
                delay(s.pauseMs.random().toLong())
                // Never act over a hit or the death sequence
                if (currentBusy()) continue
                life.act(s.actions.random())
            }
        }
    }
    return life
}

private suspend fun PetLife.act(action: LifeAction) {
    when (action) {
        LifeAction.HOP -> {
            squash.animateTo(0.06f, tween(90))
            coroutineScope {
                launch { squash.animateTo(-0.04f, tween(140)) }
                hop.animateTo(HOP_HEIGHT, tween(190, easing = LinearOutSlowInEasing))
            }
            coroutineScope {
                launch { squash.animateTo(0f, tween(160)) }
                hop.animateTo(0f, tween(190, easing = FastOutLinearInEasing))
            }
            squash.animateTo(0.05f, tween(70))
            squash.animateTo(0f, tween(180))
        }
        LifeAction.TURN -> {
            squash.animateTo(0.03f, tween(90))
            facing.animateTo(-facing.targetValue, tween(260))
            squash.animateTo(0f, tween(140))
        }
        LifeAction.WIGGLE -> for (deg in listOf(4f, -4f, 3f, -2f, 0f)) tilt.animateTo(deg, tween(90))
        LifeAction.GLANCE -> {
            val side = if (kotlin.random.Random.nextBoolean()) 6f else -6f
            tilt.animateTo(side, tween(260))
            delay((700..1_300).random().toLong())
            tilt.animateTo(0f, tween(380))
        }
        LifeAction.SIGH -> {
            squash.animateTo(-0.035f, tween(700))
            squash.animateTo(0.03f, tween(900))
            squash.animateTo(0f, tween(600))
        }
    }
}

// Where the pets' paws rest in their 512 px composition (y = 470)
private const val PAW_LINE = 470f / 512f

// How much flatter a dead body squashes when hit
private const val DEAD_FLOP = 0.08f

// Bracing for an incoming shot
private const val COWER = 0.05f
private const val LEAN_AWAY_DEGREES = 5f

// Every pet's slow procedural motion steps on one shared grid, so several pets on screen (the picker, the
// card) and the pose and breathing of one pet redraw in the same frame instead of each timer in its own.
// Posted straight to the main looper: delay() in a Compose effect goes through the coroutine timer
// thread, which woke about 40 times a second just to hand each tick back to the main thread
suspend fun awaitPetTick() {
    val now = SystemClock.uptimeMillis()
    awaitUptime(now + PET_TICK_MS - now % PET_TICK_MS)
}

private suspend fun awaitUptime(at: Long) = suspendCancellableCoroutine { cont ->
    val resume = Runnable { cont.resume(Unit) }
    mainHandler.postAtTime(resume, at)
    cont.invokeOnCancellation { mainHandler.removeCallbacks(resume) }
}

private val mainHandler = Handler(Looper.getMainLooper())

// Hands animations at most one frame every minMs, waiting on the main looper in between rather than
// asking for every display frame
private class SteppedFrameClock(private val clock: MonotonicFrameClock, private val minMs: Long) : MonotonicFrameClock {
    private var lastMs = 0L

    override suspend fun <R> withFrameNanos(onFrame: (frameTimeNanos: Long) -> R): R {
        // Ask for the frame a little early, so it lands on the vsync nearest the step rather than after it
        val at = lastMs + minMs - VSYNC_SLACK_MS
        if (at > SystemClock.uptimeMillis()) awaitUptime(at)
        return clock.withFrameNanos { nanos ->
            lastMs = SystemClock.uptimeMillis()
            onFrame(nanos)
        }
    }
}

private const val ACTION_FRAME_MS = 33L
private const val VSYNC_SLACK_MS = 4L

// About 15 fps
private const val PET_TICK_MS = 66L
// An idle shows every 4th Lottie frame (30 fps) every 2nd tick, so it still plays in real time
const val IDLE_FRAME_STRIDE = 4
private const val IDLE_TICKS_PER_FRAME = 2

// Decoded once per overlay controller and shared by every volley
class WeaponArt(
    val bow: ImageBitmap,
    val blaster: ImageBitmap,
    val machineGun: ImageBitmap,
    val bolt: ImageBitmap,
    val pellet: ImageBitmap,
    val puff: ImageBitmap,
) {
    fun weapon(weapon: Weapon) = when (weapon) {
        Weapon.BOW -> bow
        Weapon.BLASTER -> blaster
        Weapon.MACHINE_GUN -> machineGun
    }

    fun projectile(weapon: Weapon) = if (weapon == Weapon.MACHINE_GUN) pellet else bolt

    companion object {
        fun load(resources: Resources): WeaponArt {
            fun decode(@DrawableRes id: Int) = BitmapFactory.decodeResource(resources, id).asImageBitmap()
            return WeaponArt(
                bow = decode(R.drawable.weapon_bow),
                blaster = decode(R.drawable.weapon_blaster),
                machineGun = decode(R.drawable.weapon_machine_gun),
                bolt = decode(R.drawable.projectile_bolt),
                pellet = decode(R.drawable.projectile_pellet),
                puff = decode(R.drawable.effect_puff),
            )
        }
    }
}

// One reel's shot: the weapon at the launch point, then one arrow or a short burst along the same
// homing path. Only the lead projectile's landing affects the pet.
data class Volley(val id: Long, val weapon: Weapon, val path: HomingPath, val durationMs: Int, val petSizePx: Float) {
    val style get() = weaponStyle(weapon)
    val lastShotMs get() = (style.shots - 1) * style.shotSpacingMs
    // Until the last projectile has landed and its puff faded
    val totalMs get() = durationMs + lastShotMs + IMPACT_PUFF_MS
}

// Full-screen, untouchable layer: projectiles home in on the animal along curved paths.
// Paths are in screen coordinates; origin is where this window actually sits on screen.
@Composable
fun ArrowLayer(volleys: List<Volley>, art: WeaponArt, origin: IntOffset = IntOffset.Zero) {
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationX = -origin.x.toFloat()
                translationY = -origin.y.toFloat()
            },
    ) {
        volleys.forEach { volley -> key(volley.id) { VolleyView(volley, art) } }
    }
}

@Composable
private fun VolleyView(volley: Volley, art: WeaponArt) {
    val elapsed = remember { Animatable(0f) }
    LaunchedEffect(volley.id) { elapsed.animateTo(volley.totalMs.toFloat(), tween(volley.totalMs, easing = LinearEasing)) }
    val style = volley.style
    val path = volley.path
    val size = volley.petSizePx
    Canvas(Modifier.fillMaxSize()) {
        val ms = elapsed.value
        // The weapon pokes in at the launch point, aimed along the opening heading, muzzle on the path
        val aim = path.rotation(0f)
        val weaponLen = size * WEAPON_SIZE
        val (ux, uy) = heading(aim)
        val visibleUntil = volley.lastShotMs + 160f
        val weaponAlpha = when {
            ms < WEAPON_FADE_MS -> ms / WEAPON_FADE_MS
            ms < visibleUntil -> 1f
            else -> (1f - (ms - visibleUntil) / WEAPON_FADE_MS).coerceAtLeast(0f)
        }
        if (weaponAlpha > 0f) {
            drawSprite(art.weapon(volley.weapon), path.fromX - ux * weaponLen * 0.4f, path.fromY - uy * weaponLen * 0.4f, weaponLen, aim, weaponAlpha)
        }
        if (volley.weapon == Weapon.BOW) return@Canvas
        for (shot in 0 until style.shots) {
            val sinceFired = ms - shot * style.shotSpacingMs
            if (sinceFired < 0f) continue
            if (sinceFired < MUZZLE_PUFF_MS) {
                val f = sinceFired / MUZZLE_PUFF_MS
                drawSprite(art.puff, path.fromX, path.fromY, size * 0.2f * (0.7f + 0.4f * f), aim, 0.85f * (1f - f))
            }
            val local = sinceFired / volley.durationMs
            if (local <= 1f) {
                val t = FastOutLinearInEasing.transform(local)
                val (x, y) = path.point(t)
                drawTrail(path, t, size * style.projectileLength * 0.12f)
                drawSprite(art.projectile(volley.weapon), x, y, size * style.projectileLength, path.rotation(t), 1f)
            } else {
                // Soft puff where it lands; later shots of a burst are only this, never more damage
                val f = (sinceFired - volley.durationMs) / IMPACT_PUFF_MS
                if (f < 1f) drawSprite(art.puff, path.toX, path.toY, size * 0.16f * (0.8f + 0.4f * f), 0f, 0.7f * (1f - f))
            }
        }
    }
    if (volley.weapon == Weapon.BOW) Arrow(path, volley.durationMs, size * style.projectileLength)
}

// Unit vector of an up-pointing sprite rotated by the given degrees
internal fun heading(degrees: Float): Pair<Float, Float> {
    val r = Math.toRadians(degrees.toDouble())
    return sin(r).toFloat() to -cos(r).toFloat()
}

// Sprites are drawn pointing up, centred on (cx, cy), heightPx long
private fun DrawScope.drawSprite(image: ImageBitmap, cx: Float, cy: Float, heightPx: Float, rotation: Float, alpha: Float) {
    val w = heightPx * image.width / image.height
    rotate(rotation, Offset(cx, cy)) {
        drawImage(
            image,
            dstOffset = IntOffset((cx - w / 2).roundToInt(), (cy - heightPx / 2).roundToInt()),
            dstSize = IntSize(w.roundToInt().coerceAtLeast(1), heightPx.roundToInt().coerceAtLeast(1)),
            alpha = alpha.coerceIn(0f, 1f),
            filterQuality = FilterQuality.Medium,
        )
    }
}

// Short tapered trail behind a projectile, fading from 35% to nothing
private fun DrawScope.drawTrail(path: HomingPath, t: Float, widthPx: Float) {
    val samples = 6
    for (i in 0 until samples) {
        val a = (t - 0.12f * (i + 1) / samples).coerceAtLeast(0f)
        val b = (t - 0.12f * i / samples).coerceAtLeast(0f)
        if (b <= 0f) continue
        val (ax, ay) = path.point(a)
        val (bx, by) = path.point(b)
        drawLine(
            color = Color.White.copy(alpha = 0.35f * (1 - i / samples.toFloat())),
            start = Offset(ax, ay),
            end = Offset(bx, by),
            strokeWidth = widthPx * (1 - i / samples.toFloat()),
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun Arrow(path: HomingPath, durationMs: Int, lengthPx: Float) {
    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.arrow))
    val progress = remember { Animatable(0f) }
    // Constant-to-accelerating speed through contact; no ease-out at the target
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(durationMs, easing = FastOutLinearInEasing)) }
    if (progress.value >= 1f) return

    val density = LocalDensity.current
    val heightPx = lengthPx
    val widthPx = heightPx * 0.375f
    Canvas(Modifier.fillMaxSize()) { drawTrail(path, progress.value, widthPx * 0.18f) }
    LottieAnimation(
        composition = composition,
        iterations = LottieConstants.IterateForever,
        modifier = Modifier
            .size(with(density) { widthPx.toDp() }, with(density) { heightPx.toDp() })
            .offset {
                // The tip rides the path (centre sits behind it along the heading), so contact lands on the target
                val (x, y) = path.point(progress.value)
                val (ux, uy) = heading(path.rotation(progress.value))
                val cx = x - ux * heightPx * 0.45f
                val cy = y - uy * heightPx * 0.45f
                IntOffset((cx - widthPx / 2).roundToInt(), (cy - heightPx / 2).roundToInt())
            }
            .graphicsLayer { rotationZ = path.rotation(progress.value) },
    )
}

// "The animal talks": a speech bubble with only today's reel count
@Composable
fun CountBubble(count: Int, tailDown: Boolean) {
    val tail = GenericShape { size, _ ->
        moveTo(size.width / 2 - 14f, 0f)
        lineTo(size.width / 2 + 14f, 0f)
        lineTo(size.width / 2, size.height)
        close()
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (!tailDown) Box(Modifier.size(28.dp, 12.dp).rotate(180f).background(Color.White, tail))
        Box(
            Modifier
                .background(Color.White, RoundedCornerShape(18.dp))
                .padding(horizontal = 18.dp, vertical = 6.dp),
        ) {
            Text(count.toString(), color = Color(0xFF2B2B3A), fontSize = 28.sp, fontWeight = FontWeight.Bold)
        }
        if (tailDown) Box(Modifier.size(28.dp, 12.dp).background(Color.White, tail))
    }
}
