package dev.vishnuv.realitycheck.overlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.annotation.RawRes
import androidx.annotation.WorkerThread
import com.airbnb.lottie.LottieCompositionFactory
import com.airbnb.lottie.LottieDrawable
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.pack.InstalledPack
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.pack.ProjectileSpec
import dev.vishnuv.realitycheck.scene.Motion
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.scene.frames.showing

// The scenes that ship with the app; user-made scenes come from installed packs
enum class SceneChoice(val label: String, @RawRes val petRes: Int?) {
    CAR("Car", null),
    CAT("Cat", R.raw.animal_cat),
    DOG("Dog", R.raw.animal_dog),
    BUNNY("Bunny", R.raw.animal_bunny),
    PANDA("Panda", R.raw.animal_panda),
    ;

    val ref: SceneRef get() = SceneRef.BuiltIn(name)

    companion object {
        fun from(ref: SceneRef.BuiltIn) = entries.firstOrNull { it.name == ref.name } ?: CAT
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
        is SceneRef.BuiltIn -> builtIn(context, SceneChoice.from(ref), sizePx)
        is SceneRef.Installed -> packs.get(ref.localId)
            ?.let { pack ->
                runCatching {
                    if (pack.manifest.isFrameScene) frames(FrameScenes.pack(packs, pack), framesShown) else fromPack(context, packs, pack, sizePx)
                }.getOrNull()
            }
            ?: builtIn(context, SceneChoice.CAT, sizePx)
        is SceneRef.Lab -> runCatching { frames(FrameScenes.lab(context, ref.id), framesShown) }.getOrNull() ?: builtIn(context, SceneChoice.CAT, sizePx)
    }

    // The frame test scenes in this build (none in release)
    fun labScenes(context: Context): List<LabScene> = FrameScenes.labScenes(context)

    private fun frames(full: FrameScene, framesShown: Int?): PreparedScene {
        val scene = framesShown?.let { FrameScene(full.id, full.file.showing(it), full.art) } ?: full
        return PreparedScene { ctx, host, px, motion, alwaysOn -> FrameOverlay(ctx, host, scene, px, motion, alwaysOn) }
    }

    private fun fromPack(context: Context, packs: PackStore, pack: InstalledPack, sizePx: Int): PreparedScene {
        val spec = pack.manifest.projectile ?: error("Missing projectile")
        val alongPath = spec.motion == ProjectileSpec.ALONG_PATH
        val file = packs.file(pack.localId, spec.image) ?: error("Missing projectile")
        val art = SceneArt.pack(packs, pack, sizePx)
        return still(context, art, SceneArt.decodeFile(file, projectileSize(alongPath, sizePx)), alongPath, spec.angle, sizePx)
    }

    // A user scene from art already decoded: an installed pack, or the builder's preview
    @WorkerThread
    fun still(context: Context, art: SceneArt, projectile: Bitmap, alongPath: Boolean, angle: Float, sizePx: Int): PreparedScene {
        val flying = Projectile(projectile, alongPath, if (alongPath) angle else 0f)
        val puff = puff(context, sizePx)
        return PreparedScene { ctx, host, px, motion, _ -> SceneOverlay(ctx, host, Scene(StillTargetView(ctx, art, puff), flying), px, motion) }
    }

    // How big a user scene's projectile is drawn: a nose-first one is long, a tumbling one small
    fun projectileSize(alongPath: Boolean, sizePx: Int) = if (alongPath) sizePx / 2 else sizePx / 5

    private fun builtIn(context: Context, choice: SceneChoice, sizePx: Int): PreparedScene {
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
