package dev.vishnuv.realitycheck.doomscroll

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import dev.vishnuv.realitycheck.doomscroll.service.AnimalOverlayContent
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs

// The pose must hold steady while a shot is incoming: two playback loops once drove the pet at the
// same time and the healthy and afraid poses alternated every frame, which read as fast vibration
class PoseStabilityCheck {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun afraidPoseHoldsSteady() {
        var incoming by mutableStateOf<Float?>(null)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            Box(Modifier.size(200.dp).background(Color(0xFF8899AA))) {
                AnimalOverlayContent(Animal.DOG, AnimalState(0, false), reaction = null, incoming = incoming, modifier = Modifier.fillMaxSize())
            }
        }
        // Lottie parses on a background thread; give it real time while the idle loop runs
        repeat(6) {
            Thread.sleep(200)
            rule.mainClock.advanceTimeBy(100)
        }
        incoming = 0f
        // Past the brace's 140 ms lean, then frame by frame; short of PetLife's first action (1.8 s)
        rule.mainClock.advanceTimeBy(200)
        var previous: Bitmap? = null
        var worst = 0f
        repeat(10) {
            rule.mainClock.advanceTimeBy(34)
            Thread.sleep(40)
            val frame = rule.onRoot().captureToImage().asAndroidBitmap()
            previous?.let { worst = maxOf(worst, changedFraction(it, frame)) }
            previous = frame
        }
        assertTrue("pose flips between frames: ${(worst * 100).toInt()}% of pixels changed", worst < 0.05f)
    }

    // Share of pixels whose colour changed clearly; breathing and sway only shift edges a little
    private fun changedFraction(a: Bitmap, b: Bitmap): Float {
        val w = minOf(a.width, b.width)
        val h = minOf(a.height, b.height)
        val pa = IntArray(w * h).also { a.getPixels(it, 0, w, 0, 0, w, h) }
        val pb = IntArray(w * h).also { b.getPixels(it, 0, w, 0, 0, w, h) }
        var changed = 0
        for (i in pa.indices) {
            val x = pa[i]
            val y = pb[i]
            val d = abs((x shr 16 and 0xFF) - (y shr 16 and 0xFF)) + abs((x shr 8 and 0xFF) - (y shr 8 and 0xFF)) + abs((x and 0xFF) - (y and 0xFF))
            if (d > 90) changed++
        }
        return changed.toFloat() / pa.size
    }
}
