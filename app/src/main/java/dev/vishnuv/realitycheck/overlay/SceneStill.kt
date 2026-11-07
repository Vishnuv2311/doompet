package dev.vishnuv.realitycheck.overlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.annotation.WorkerThread
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.scene.frames.ParsedScene
import dev.vishnuv.realitycheck.scene.frames.SceneFile
import dev.vishnuv.realitycheck.scene.frames.parseScene
import dev.vishnuv.realitycheck.scene.frames.showing
import dev.vishnuv.realitycheck.scene.stageFor
import dev.vishnuv.realitycheck.scene.frames.stageFor as frameStageFor

// A scene at a stage as one still picture, for app screens (the scene cards, the record's day faces, the
// obituary's dead pet). Nothing here runs per frame: stills are decoded once, at the size they're drawn.

// What a still shows: a built-in pet's pose, the car, or a frame scene's frame
enum class StillKind { PET, CAR, FRAMES }

// A pack that is gone draws the cat, as Scenes.prepare does
fun stillKindFor(ref: SceneRef, packExists: Boolean): StillKind = when (ref) {
    is SceneRef.BuiltIn -> SceneChoice.from(ref).let {
        when {
            it.frames != null -> StillKind.FRAMES
            it.petRes == null -> StillKind.CAR
            else -> StillKind.PET
        }
    }
    is SceneRef.Installed -> if (packExists) StillKind.FRAMES else StillKind.PET
    is SceneRef.Lab -> StillKind.FRAMES
}

// For each stage, the first entry of its idle clip: the frame a stage holds at rest
fun stillFrames(scene: SceneFile): List<Int> = scene.stages.map { scene.clips.getValue(it.idle).frames.first() }

// Which still shows at today's count: a pet's idle_0..idle_4 then dead, the car intact then wrecked, a
// frame scene's stages
fun stillIndex(kind: StillKind, scene: SceneFile?, count: Int, limit: Int): Int = when (kind) {
    StillKind.PET -> stageFor(count, limit, PET_MARKERS.size)
    StillKind.CAR -> stageFor(count, limit, CAR_STAGES)
    StillKind.FRAMES -> frameStageFor(scene!!, count, limit)
}

// One still per stage; a stage that wasn't asked for (or didn't draw) is null. kind is what was drawn, so
// it is PET when a scene fell back to the cat.
class SceneStills(val kind: StillKind, val scene: SceneFile?, val stills: List<Bitmap?>) {
    fun at(count: Int, limit: Int): Bitmap? = stills.getOrNull(stillIndex(kind, scene, count, limit))
}

object SceneStill {
    // Decodes only the stage indexes asked for (null: every stage), each a square sizePx ARGB_8888 bitmap
    // with a transparent ground, the art fitted and centred. Any failure gives the cat's stills; asked
    // indexes belong to the scene, not the cat, so then every one of the cat's stills is drawn.
    @WorkerThread
    fun render(
        context: Context, ref: SceneRef, packs: PackStore, sizePx: Int,
        stages: Set<Int>? = null, framesShown: Int? = null,
    ): SceneStills {
        val wanted = stillKindFor(ref, packExists = true)
        return draw(context, ref, packs, sizePx, framesShown) { kind, _ -> stages.takeIf { kind == wanted } }
    }

    // The one still for today's count
    @WorkerThread
    fun one(context: Context, ref: SceneRef, packs: PackStore, sizePx: Int, count: Int, limit: Int, framesShown: Int? = null): Bitmap? =
        draw(context, ref, packs, sizePx, framesShown) { kind, scene -> setOf(stillIndex(kind, scene, count, limit)) }.at(count, limit)

    // The built-in cat's healthy pose (idle_0), which needs no pack store; drawn under the same lock as every pet still
    @WorkerThread
    fun healthyCat(context: Context, sizePx: Int): Bitmap? = pet(context, SceneChoice.CAT, sizePx, setOf(0)).stills[0]

    // Only the final stage (the dead pose, the wrecked car, the last stage's idle frame); at(1, 1) gives it
    @WorkerThread
    fun end(context: Context, ref: SceneRef, packs: PackStore, sizePx: Int, framesShown: Int? = null): SceneStills =
        draw(context, ref, packs, sizePx, framesShown) { kind, scene -> setOf(stillIndex(kind, scene, 1, 1)) }

    // pick: which stage indexes to draw, once it is known what is drawn (null: all of them)
    private fun draw(
        context: Context, ref: SceneRef, packs: PackStore, sizePx: Int, framesShown: Int?,
        pick: (StillKind, SceneFile?) -> Set<Int>?,
    ): SceneStills {
        fun cat() = pet(context, SceneChoice.CAT, sizePx, pick(StillKind.PET, null))
        return try {
            when (ref) {
                is SceneRef.BuiltIn -> {
                    val choice = SceneChoice.from(ref)
                    val id = choice.frames
                    when {
                        id != null -> {
                            val dir = "${FrameScenes.BUILT_IN_DIR}/$id"
                            val scene = (FrameScenes.builtInFile(context, id) ?: return cat()).shown(framesShown)
                            frames(scene, sizePx, pick(StillKind.FRAMES, scene)) { name, px -> SceneArt.decodeAsset(context.assets, "$dir/$name", px) }
                        }
                        choice.petRes == null -> car(context, sizePx, pick(StillKind.CAR, null))
                        else -> pet(context, choice, sizePx, pick(StillKind.PET, null))
                    }
                }
                is SceneRef.Installed -> {
                    val id = ref.localId
                    packs.get(id) ?: return cat()
                    val scene = (packs.scene(id) ?: return cat()).shown(framesShown)
                    frames(scene, sizePx, pick(StillKind.FRAMES, scene)) { name, px ->
                        SceneArt.decodeFile(packs.file(id, name) ?: error("Pack $id: no $name"), px)
                    }
                }
                is SceneRef.Lab -> {
                    val assets = context.assets
                    val text = assets.open("$LAB_DIR/${ref.id}/scene.json").bufferedReader().use { it.readText() }
                    val scene = ((parseScene(text) as? ParsedScene.Ok)?.scene ?: return cat()).shown(framesShown)
                    frames(scene, sizePx, pick(StillKind.FRAMES, scene)) { name, px -> SceneArt.decodeAsset(assets, "$LAB_DIR/${ref.id}/$name", px) }
                }
            }
        } catch (e: Exception) {
            cat()
        }
    }

    private fun SceneFile.shown(framesShown: Int?) = framesShown?.let(::showing) ?: this

    // One Lottie load for every pose asked; the drawable and its atlas (about 9 MB decoded) are dropped on
    // return. Screens may ask for several stills at once, so a lock keeps one atlas in memory across the
    // whole process. A pet that won't load gives no stills rather than a crash.
    private fun pet(context: Context, choice: SceneChoice, sizePx: Int, stages: Set<Int>?): SceneStills {
        val asked = PET_MARKERS.indices.filter { stages == null || it in stages }
        val poses = arrayOfNulls<Bitmap>(PET_MARKERS.size)
        if (asked.isNotEmpty()) {
            try {
                synchronized(PET_LOCK) {
                    val drawable = PoseRenderer(context, choice.petRes ?: R.raw.animal_cat).load()
                    for (i in asked) poses[i] = drawable.renderMarker(PET_MARKERS[i], sizePx)
                }
            } catch (e: Exception) {
                // The poses drawn before the failure stay
            }
        }
        return SceneStills(StillKind.PET, null, poses.toList())
    }

    private fun car(context: Context, sizePx: Int, stages: Set<Int>?): SceneStills {
        val res = context.resources
        val stills = arrayOfNulls<Bitmap>(CAR_ART.size)
        try {
            CAR_ART.forEachIndexed { i, id -> if (stages == null || i in stages) stills[i] = square(SceneArt.decode(res, id, sizePx), sizePx) }
        } catch (e: Exception) {
            // The cat stands in; let go of what was decoded
            stills.forEach { it?.recycle() }
            throw e
        }
        return SceneStills(StillKind.CAR, null, stills.toList())
    }

    // Decodes only the frames the asked stages hold, each once even when stages share it. A frame that
    // won't decode throws (the cat stands in), after what was decoded is let go.
    private fun frames(scene: SceneFile, sizePx: Int, stages: Set<Int>?, decode: (String, Int) -> Bitmap): SceneStills {
        val held = stillFrames(scene)
        val decoded = HashMap<Int, Bitmap>()
        try {
            val stills = held.mapIndexed { i, frame ->
                if (stages == null || i in stages) decoded.getOrPut(frame) { square(decode(scene.frames[frame], sizePx), sizePx) } else null
            }
            return SceneStills(StillKind.FRAMES, scene, stills)
        } catch (e: Exception) {
            decoded.values.forEach(Bitmap::recycle)
            throw e
        }
    }

    // The art fitted and centred in a transparent square; art already that square is kept as it is
    private fun square(art: Bitmap, sizePx: Int): Bitmap {
        if (art.width == sizePx && art.height == sizePx && art.config == Bitmap.Config.ARGB_8888) return art
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val scale = minOf(sizePx.toFloat() / art.width, sizePx.toFloat() / art.height)
        val w = art.width * scale
        val h = art.height * scale
        val left = (sizePx - w) / 2f
        val top = (sizePx - h) / 2f
        Canvas(out).drawBitmap(art, null, RectF(left, top, left + w, top + h), Paint(Paint.FILTER_BITMAP_FLAG))
        art.recycle()
        return out
    }

    // FrameScenes keeps the test scenes here in the assets
    private const val LAB_DIR = "scenes"
    // Held while a pet's Lottie and its atlas are loaded and rendered
    private val PET_LOCK = Any()
    private val CAR_ART = listOf(R.drawable.scene_car_intact, R.drawable.scene_car_final)
}

// The built-in pets' stages are these Lottie markers (see petPose)
internal val PET_MARKERS = listOf("idle_0", "idle_1", "idle_2", "idle_3", "idle_4", "dead")
internal const val CAR_STAGES = 2
