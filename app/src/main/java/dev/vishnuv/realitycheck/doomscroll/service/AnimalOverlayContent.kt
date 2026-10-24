package dev.vishnuv.realitycheck.doomscroll.service

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieClipSpec
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieAnimatable
import com.airbnb.lottie.compose.rememberLottieComposition
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.doomscroll.Animal
import dev.vishnuv.realitycheck.doomscroll.AnimalMarkers
import dev.vishnuv.realitycheck.doomscroll.AnimalState
import kotlin.math.roundToInt

const val ARROW_FLIGHT_MS = 350
private const val JOLT_MS = 200

// One-shot reaction to play; id changes for every impact so the same reaction can replay
data class ReactionEvent(val id: Long, val reaction: Reaction)

@Composable
fun AnimalOverlayContent(animal: Animal, state: AnimalState, reaction: ReactionEvent?, modifier: Modifier = Modifier) {
    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(animal.lottieRes))
    val animatable = rememberLottieAnimatable()
    val jolt = remember { Animatable(0f) }
    val idle = if (state.dead) AnimalMarkers.DEAD else AnimalMarkers.idle(state.stage)

    LaunchedEffect(composition, idle, reaction?.id) {
        val c = composition ?: return@LaunchedEffect
        when (reaction?.reaction) {
            Reaction.HIT -> animatable.animate(c, clipSpec = LottieClipSpec.Markers(AnimalMarkers.HIT, AnimalMarkers.HIT), iterations = 1)
            Reaction.DEATH -> animatable.animate(c, clipSpec = LottieClipSpec.Markers(AnimalMarkers.DEATH, AnimalMarkers.DEATH), iterations = 1)
            Reaction.JOLT, null -> Unit
        }
        animatable.animate(c, clipSpec = LottieClipSpec.Markers(idle, idle), iterations = LottieConstants.IterateForever)
    }
    LaunchedEffect(reaction?.id) {
        if (reaction?.reaction != Reaction.JOLT) return@LaunchedEffect
        for (target in listOf(6f, -6f, 3f, 0f)) jolt.animateTo(target, tween(JOLT_MS / 4))
    }

    val density = LocalDensity.current
    LottieAnimation(
        composition = composition,
        progress = { animatable.progress },
        modifier = modifier.offset { IntOffset(with(density) { jolt.value.dp.roundToPx() }, 0) },
    )
}

data class ArrowFlight(val id: Long, val fromX: Float, val fromY: Float, val toX: Float, val toY: Float)

// Full-screen, untouchable layer: arrows fly from bottom-centre to the animal
@Composable
fun ArrowLayer(flights: List<ArrowFlight>) {
    Box(Modifier.fillMaxSize()) {
        flights.forEach { flight -> key(flight.id) { Arrow(flight) } }
    }
}

@Composable
private fun Arrow(flight: ArrowFlight) {
    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.arrow))
    val progress = remember { Animatable(0f) }
    LaunchedEffect(flight.id) { progress.animateTo(1f, tween(ARROW_FLIGHT_MS, easing = FastOutLinearInEasing)) }

    val density = LocalDensity.current
    val width = 36.dp
    val height = 96.dp
    val halfW = with(density) { width.toPx() } / 2
    val halfH = with(density) { height.toPx() } / 2
    val rotation = arrowRotationDegrees(flight.fromX, flight.fromY, flight.toX, flight.toY)
    LottieAnimation(
        composition = composition,
        iterations = LottieConstants.IterateForever,
        modifier = Modifier
            .size(width, height)
            .offset {
                val t = progress.value
                IntOffset(
                    (flight.fromX + (flight.toX - flight.fromX) * t - halfW).roundToInt(),
                    (flight.fromY + (flight.toY - flight.fromY) * t - halfH).roundToInt(),
                )
            }
            .rotate(rotation),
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
