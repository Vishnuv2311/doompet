package dev.vishnuv.realitycheck.overlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.annotation.RawRes
import com.airbnb.lottie.LottieCompositionFactory
import com.airbnb.lottie.LottieDrawable
import dev.vishnuv.realitycheck.R

// The scenes that ship with the app. User-made scenes come later from packs.
enum class SceneChoice(val label: String, @RawRes val petRes: Int?) {
    CAR("Car", null),
    CAT("Cat", R.raw.animal_cat),
    DOG("Dog", R.raw.animal_dog),
    BUNNY("Bunny", R.raw.animal_bunny),
    PANDA("Panda", R.raw.animal_panda),
    ;

    companion object {
        val DEFAULT = CAT
        fun from(name: String?) = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

class Scene(val target: Target, val projectile: Projectile)

object Scenes {
    fun build(context: Context, choice: SceneChoice, sizePx: Int): Scene {
        val petRes = choice.petRes
        return if (petRes == null) {
            Scene(
                StillTargetView(context, SceneArt.car(context.resources, sizePx)),
                Projectile(SceneArt.decode(context.resources, R.drawable.scene_stone, sizePx / 5), pointsAlongPath = false),
            )
        } else {
            // The arrow art stands upright, head at the top
            val arrow = arrow(context, (sizePx * ARROW_LENGTH).toInt())
            Scene(
                PetTargetView(context, PoseRenderer(context, petRes), sizePx, StuckArrowPoints.of(choice), arrow),
                Projectile(arrow, pointsAlongPath = true, bitmapAngle = -90f),
            )
        }
    }

    // The flying arrow is a small Lottie; drawn once into a bitmap, it costs a plain image per frame
    private fun arrow(context: Context, lengthPx: Int): Bitmap {
        val composition = LottieCompositionFactory.fromRawResSync(context, R.raw.arrow, null).value ?: error("No arrow")
        val drawable = LottieDrawable().apply { setComposition(composition) }
        val width = lengthPx * composition.bounds.width() / composition.bounds.height()
        val bitmap = Bitmap.createBitmap(width.coerceAtLeast(1), lengthPx, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, bitmap.width, bitmap.height)
        drawable.draw(Canvas(bitmap))
        return bitmap
    }

    // Arrow length as a fraction of the pet's size
    private const val ARROW_LENGTH = 0.5f
}
