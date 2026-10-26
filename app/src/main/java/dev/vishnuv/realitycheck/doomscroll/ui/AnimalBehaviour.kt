package dev.vishnuv.realitycheck.doomscroll.ui

import android.graphics.BitmapFactory
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.doomscroll.Animal
import dev.vishnuv.realitycheck.doomscroll.service.awaitPetTick
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sin

// Each pet's own everyday behaviour for the picker: two illustrated frames (tools/animals/behaviours)
// alternated with that behaviour's rhythm, plus gentle breathing.
private data class Behaviour(
    val frames: List<Int>,
    // How long each frame holds, in order
    val holdMs: List<Long>,
    val breathPeriodMs: Int,
    val breathAmount: Float,
    val bounce: Float = 0f,
    val sleeping: Boolean = false,
)

private fun behaviour(animal: Animal) = when (animal) {
    // Curled up asleep, an ear twitching now and then
    Animal.CAT -> Behaviour(listOf(R.drawable.behaviour_cat_1, R.drawable.behaviour_cat_2), listOf(3_200L, 450L), 3_400, 0.035f, sleeping = true)
    // Bite, chew, chew
    Animal.PANDA -> Behaviour(listOf(R.drawable.behaviour_panda_1, R.drawable.behaviour_panda_2), listOf(500L, 900L), 2_600, 0.02f, bounce = 0.01f)
    // Happy tail wag
    Animal.DOG -> Behaviour(listOf(R.drawable.behaviour_dog_1, R.drawable.behaviour_dog_2), listOf(170L, 170L), 1_800, 0.02f, bounce = 0.015f)
    // Quick nibbles
    Animal.BUNNY -> Behaviour(listOf(R.drawable.behaviour_bunny_1, R.drawable.behaviour_bunny_2), listOf(240L, 240L), 1_600, 0.02f, bounce = 0.008f)
}

@Composable
fun AnimalBehaviour(animal: Animal, modifier: Modifier = Modifier) {
    val b = remember(animal) { behaviour(animal) }
    var frame by remember(animal) { mutableIntStateOf(0) }
    LaunchedEffect(animal) {
        while (true) {
            delay(b.holdMs[frame])
            // Flip on the shared tick too, so the flip draws in a frame the breathing already redraws
            awaitPetTick()
            frame = (frame + 1) % b.frames.size
        }
    }
    // Stepped on the pets' shared tick: the breathing is slow, and four tiles animating at the display's
    // rate kept the whole tab redrawing up to 120 times a second
    var phase by remember(animal) { mutableFloatStateOf(0f) }
    LaunchedEffect(animal) {
        val start = SystemClock.uptimeMillis()
        while (true) {
            phase = ((SystemClock.uptimeMillis() - start) % b.breathPeriodMs) / b.breathPeriodMs.toFloat()
            awaitPetTick()
        }
    }
    // Decoded off the main thread: painterResource decodes during layout, and the picker's eight
    // 384px frames held up the tab's first frame by about 25 ms. A tile stays empty until both are ready.
    val resources = LocalContext.current.resources
    val bitmaps by produceState<List<ImageBitmap>?>(null, b) {
        value = withContext(Dispatchers.IO) { b.frames.map { BitmapFactory.decodeResource(resources, it).asImageBitmap() } }
    }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        // Both frames stay composed so their bitmaps are decoded once; only the current one shows.
        // Decorative: the picker tile carries the pet's name
        bitmaps?.forEachIndexed { i, bitmap ->
            Image(
                bitmap = bitmap,
                contentDescription = null,
                // Moved in the draw phase, not with a graphicsLayer: a layer transform counts as a layout
                // change, and with any accessibility service on (ours included) every frame would send events
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        if (i != frame) return@drawWithContent
                        val wave = sin(2 * PI * phase).toFloat()
                        val breath = b.breathAmount * (1f + wave) / 2f
                        withTransform({
                            translate(top = -b.bounce * size.height * ((1f + wave) / 2f))
                            scale(scaleX = 1f - breath * 0.3f, scaleY = 1f + breath, pivot = Offset(size.width * 0.5f, size.height * 0.9f))
                        }) {
                            this@drawWithContent.drawContent()
                        }
                    },
            )
        }
        if (b.sleeping) Zzz(phase = { phase }, sizePx = with(LocalDensity.current) { maxWidth.toPx() })
    }
}

// Three soft z's drifting up and fading, staggered
@Composable
private fun Zzz(phase: () -> Float, sizePx: Float) {
    // One Canvas in the draw phase: animated Text nodes (moved or faded by layers) would count as
    // layout changes and send accessibility events every frame
    val measurer = rememberTextMeasurer()
    val zs = remember(measurer) {
        List(3) { i ->
            measurer.measure("z", TextStyle(color = Color(0xFF8A9BB8), fontWeight = FontWeight.Bold, fontSize = (9 + 3 * i).sp))
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        zs.forEachIndexed { i, z ->
            val t = (phase() + i / 3f) % 1f
            drawText(
                z,
                topLeft = Offset(
                    size.width - z.size.width - sizePx * 0.22f + sizePx * 0.12f * t,
                    sizePx * 0.42f - sizePx * 0.32f * t,
                ),
                alpha = if (t < 0.15f) t / 0.15f else 1f - t,
            )
        }
    }
}
