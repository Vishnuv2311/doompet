package dev.vishnuv.realitycheck.doomscroll

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.vishnuv.realitycheck.doomscroll.service.AnimalOverlayContent
import org.junit.Rule
import org.junit.Test
import java.io.File

// Renders each dead pet with 5 and 40 stuck arrows into Android/data/<pkg>/files/render/ for visual review
// (run with -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true so the files survive)
class StuckArrowsRenderCheck {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun render() {
        var shown by mutableStateOf(Animal.CAT to 5)
        val out = File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null), "render").apply { mkdirs() }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            key(shown) {
                Box(Modifier.size(300.dp).background(Color(0xFF8899AA))) {
                    AnimalOverlayContent(shown.first, AnimalState(4, true), reaction = null, stuckCount = shown.second, modifier = Modifier.fillMaxSize())
                }
            }
        }
        for (a in Animal.entries) for (n in listOf(5, 40)) {
            shown = a to n
            // Lottie parses on a background thread; give it real time, then let frames run
            repeat(8) {
                Thread.sleep(250)
                rule.mainClock.advanceTimeBy(250)
            }
            val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
            File(out, "stuck_${a.name.lowercase()}_$n.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
