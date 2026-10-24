package dev.vishnuv.realitycheck.doomscroll

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.airbnb.lottie.LottieCompositionFactory
import com.airbnb.lottie.LottieDrawable
import dev.vishnuv.realitycheck.R
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

// Renders key frames of every animal with the real Lottie renderer into contact sheets
// (Android/data/<pkg>/files/render/) so the art can be reviewed without the app UI.
@RunWith(AndroidJUnit4::class)
class AnimalRenderCheck {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val tile = 256

    private val frames = listOf(
        "idle_0" to 10f, "glance" to 40f, "meow" to 115f, "hop" to 160f,
        "idle_1" to 230f, "idle_2" to 400f, "idle_3" to 540f, "idle_4" to 660f,
        "hit shut" to 722f, "hit after" to 745f, "death look" to 765f, "reach" to 778f,
        "buckle" to 790f, "falling" to 800f, "lying" to 830f, "last breath" to 842f,
        "still" to 870f, "spirit" to 905f, "dead" to 950f,
    )

    @Test
    fun renderAnimals() {
        for (animal in Animal.entries) {
            val composition = LottieCompositionFactory.fromRawResSync(context, animal.lottieRes).value
            assertNotNull("composition for $animal", composition)
            listOf(AnimalMarkers.HIT, AnimalMarkers.DEATH, AnimalMarkers.DEAD, AnimalMarkers.idle(4)).forEach {
                assertNotNull("$animal marker $it", composition!!.getMarker(it))
            }
            save(sheet(animal.lottieRes, frames), "${animal.name.lowercase()}.png")
        }
        val arrowFrames = listOf("0" to 0f, "3" to 3f, "5" to 5f, "8" to 8f)
        save(sheet(R.raw.arrow, arrowFrames), "arrow.png")
    }

    private fun sheet(res: Int, frames: List<Pair<String, Float>>): Bitmap {
        val composition = LottieCompositionFactory.fromRawResSync(context, res).value!!
        // A bare LottieDrawable has no view callback, so it never decodes embedded images; do what lottie-compose does
        composition.images.values.filter { it.bitmap == null && it.fileName.startsWith("data:") }.forEach { asset ->
            val bytes = Base64.decode(asset.fileName.substringAfter(','), Base64.DEFAULT)
            asset.bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }
        val cols = 5
        val rows = (frames.size + cols - 1) / cols
        val bitmap = Bitmap.createBitmap(cols * tile, rows * (tile + 28), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap).apply { drawColor(Color.rgb(40, 40, 48)) }
        val label = Paint().apply { color = Color.WHITE; textSize = 22f; isAntiAlias = true }
        frames.forEachIndexed { i, (name, frame) ->
            val x = (i % cols) * tile
            val y = (i / cols) * (tile + 28)
            val drawable = LottieDrawable().apply {
                this.composition = composition
                this.frame = frame.toInt()
            }
            val scale = minOf(tile.toFloat() / composition.bounds.width(), tile.toFloat() / composition.bounds.height())
            canvas.save()
            canvas.translate(x + (tile - composition.bounds.width() * scale) / 2, y + 28f)
            canvas.scale(scale, scale)
            drawable.setBounds(0, 0, composition.bounds.width(), composition.bounds.height())
            drawable.draw(canvas)
            canvas.restore()
            canvas.drawText("$name ($frame)", x + 8f, y + 22f, label)
        }
        return bitmap
    }

    private fun save(bitmap: Bitmap, name: String) {
        val dir = File(context.getExternalFilesDir(null), "render").apply { mkdirs() }
        File(dir, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
