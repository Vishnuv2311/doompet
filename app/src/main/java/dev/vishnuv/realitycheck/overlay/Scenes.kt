package dev.vishnuv.realitycheck.overlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.annotation.RawRes
import androidx.annotation.WorkerThread
import com.airbnb.lottie.LottieCompositionFactory
import com.airbnb.lottie.LottieDrawable
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.scene.Motion
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.scene.frames.showing
import dev.vishnuv.realitycheck.stats.Stats

// The scenes that ship with the app; user-made scenes come from installed packs. A built-in is a Lottie pet
// (petRes), a frame scene in the assets' builtin/ folder (frames), or, with neither, the car.
enum class SceneChoice(val label: String, @RawRes val petRes: Int?, val frames: String? = null) {
    BABY("Baby", null, frames = "baby"),
    CAR("Car", null),
    CAT("Cat", R.raw.animal_cat),
    DOG("Dog", R.raw.animal_dog),
    BUNNY("Bunny", R.raw.animal_bunny),
    PANDA("Panda", R.raw.animal_panda),

    // Frame scenes made in tools/scenes (build.mjs). None of them dies: each ends hurt, as the baby does.
    // The names are stored in settings, so they never change once shipped.
    WET_CAT("Kitten", null, frames = "wet_cat"),
    STUNG_DOG("Puppy", null, frames = "stung_dog"),
    SNOW_BUNNY("Snow bunny", null, frames = "snow_bunny"),
    MESSY_PANDA("Messy panda", null, frames = "messy_panda"),
    OTTER("Otter", null, frames = "otter"),
    DUCKLING("Duckling", null, frames = "duckling"),
    STORY_CAT("Story cat", null, frames = "story_cat"),
    NEST("Bluebird", null, frames = "nest"),
    SQUIRREL("Squirrel", null, frames = "squirrel"),
    FOX("Fox", null, frames = "fox"),
    TORTOISE("Tortoise", null, frames = "tortoise"),
    PUP("Pup", null, frames = "pup"),
    ;

    val ref: SceneRef get() = SceneRef.BuiltIn(name)

    companion object {
        // New users start on this (SceneRef.DEFAULT); a broken or missing scene still falls back to the cat
        val DEFAULT = BABY

        fun from(ref: SceneRef.BuiltIn) = entries.firstOrNull { it.name == ref.name } ?: DEFAULT
    }
}

class Scene(val target: Target, val projectile: Projectile)

// A scene with its images decoded (background work) whose views are not made yet: views, and the
// frame clocks inside them, belong to the main thread
fun interface PreparedScene {
    // alwaysOn: a frame scene keeps moving after its idle window (other scenes ignore it)
    fun player(context: Context, host: OverlayHost, sizePx: Int, motion: () -> Motion, alwaysOn: Boolean): ScenePlayer
}

object Scenes {
    // Decodes off the main thread. A pack that is gone or unreadable falls back to the default scene
    // rather than leaving no overlay. framesShown: how many of a frame scene's frames show (null: all).
    @WorkerThread
    fun prepare(context: Context, ref: SceneRef, sizePx: Int, packs: PackStore, framesShown: Int? = null): PreparedScene = when (ref) {
        is SceneRef.BuiltIn -> builtIn(context, SceneChoice.from(ref), sizePx, framesShown)
        is SceneRef.Installed -> prepareInstalled(ref.localId, packs, framesShown) ?: builtIn(context, SceneChoice.CAT, sizePx)
        is SceneRef.Lab -> runCatching { frames(FrameScenes.lab(context, ref.id), framesShown) }.onFailure { Stats.error("test scene won't play", it) }.getOrNull()
            ?: builtIn(context, SceneChoice.CAT, sizePx)
    }

    // An installed pack as a scene, or null when it is gone or its frames won't read or decode (prepare then falls
    // back to the cat; the market's stage shows its picture instead).
    @WorkerThread
    fun prepareInstalled(localId: String, packs: PackStore, framesShown: Int? = null): PreparedScene? =
        packs.get(localId)?.let { pack ->
            runCatching { frames(FrameScenes.pack(packs, pack), framesShown) }.onFailure { Stats.error("pack won't play", it) }.getOrNull()
        }

    // The frame test scenes in this build (none in release)
    fun labScenes(context: Context): List<LabScene> = FrameScenes.labScenes(context)

    private fun frames(full: FrameScene, framesShown: Int?): PreparedScene {
        val scene = framesShown?.let { FrameScene(full.id, full.file.showing(it), full.art) } ?: full
        return PreparedScene { ctx, host, px, motion, alwaysOn -> FrameOverlay(ctx, host, scene, px, motion, alwaysOn) }
    }

    private fun builtIn(context: Context, choice: SceneChoice, sizePx: Int, framesShown: Int? = null): PreparedScene {
        // A built-in frame scene plays like a pack; one that won't read falls back to the cat
        choice.frames?.let { id ->
            return runCatching { frames(FrameScenes.builtIn(context, id), framesShown) }.onFailure { Stats.error("built-in scene $id won't play", it) }.getOrNull()
                ?: builtIn(context, SceneChoice.CAT, sizePx)
        }
        val petRes = choice.petRes
        if (petRes == null) {
            val art = SceneArt.car(context.resources, sizePx)
            val stone = Projectile(SceneArt.decode(context.resources, R.drawable.scene_stone, sizePx / 5), pointsAlongPath = false)
            val puff = puff(context, sizePx)
            return PreparedScene { ctx, host, px, motion, _ -> SceneOverlay(ctx, host, Scene(StillTargetView(ctx, art, puff), stone), px, motion) }
        }
        // The arrow art stands upright, head at the top
        val arrow = arrow(context, (sizePx * ARROW_LENGTH).toInt())
        val puff = puff(context, sizePx)
        return PreparedScene { ctx, host, px, motion, _ ->
            val scene = Scene(
                PetTargetView(ctx, PoseRenderer(ctx, petRes), sizePx, StuckArrowPoints.of(choice), arrow, puff),
                Projectile(arrow, pointsAlongPath = true, bitmapAngle = -90f),
            )
            SceneOverlay(ctx, host, scene, px, motion)
        }
    }

    // Dust puff shown on impacts and stage changes
    private fun puff(context: Context, sizePx: Int) = SceneArt.decode(context.resources, R.drawable.effect_puff, sizePx / 2)

    // The flying arrow is a small Lottie; drawn once into a bitmap, it costs a plain image per frame
    internal fun arrow(context: Context, lengthPx: Int): Bitmap {
        val composition = LottieCompositionFactory.fromRawResSync(context, R.raw.arrow, null).value ?: error("No arrow")
        val drawable = LottieDrawable().apply { setComposition(composition) }
        val width = lengthPx * composition.bounds.width() / composition.bounds.height()
        val bitmap = Bitmap.createBitmap(width.coerceAtLeast(1), lengthPx, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, bitmap.width, bitmap.height)
        drawable.draw(Canvas(bitmap))
        return bitmap
    }

    // Arrow length as a fraction of the pet's size
    internal const val ARROW_LENGTH = 0.5f
}
