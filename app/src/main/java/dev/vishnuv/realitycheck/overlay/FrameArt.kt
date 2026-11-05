package dev.vishnuv.realitycheck.overlay

import android.content.Context
import android.graphics.Bitmap
import androidx.annotation.WorkerThread
import dev.vishnuv.realitycheck.pack.InstalledPack
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.scene.frames.ParsedScene
import dev.vishnuv.realitycheck.scene.frames.SceneFile
import dev.vishnuv.realitycheck.scene.frames.fewestFrames
import dev.vishnuv.realitycheck.scene.frames.parseScene
import dev.vishnuv.realitycheck.scene.frames.shownFrames

// A frame scene's pictures: kept compressed, decoded at the size they are drawn when first shown, and
// held while they fit DECODED_CACHE_BYTES (the least recently drawn go first). A scene draws each frame at
// one of a few sizes (victim, thrower, thrown), so the cache is an array per size: a hit allocates nothing.
// A frame that won't decode is skipped (null) rather than crashing a draw, and isn't tried again.
// Main thread only.
class FrameArt(
    private val bytes: Array<ByteArray>,
    private val decode: (ByteArray, Int) -> Bitmap = { b, px -> SceneArt.decodeBytes(b, px) },
) {
    private val broken = BooleanArray(bytes.size)
    private val sizes = IntArray(MAX_SIZES)
    private val decoded = Array(MAX_SIZES) { arrayOfNulls<Bitmap>(bytes.size) }
    private val lastDrawn = Array(MAX_SIZES) { LongArray(bytes.size) }
    private var tick = 0L
    private var held = 0L

    fun bitmap(frame: Int, px: Int): Bitmap? {
        if (broken[frame]) return null
        val s = slot(px)
        lastDrawn[s][frame] = ++tick
        decoded[s][frame]?.let { return it }
        val b = try {
            decode(bytes[frame], px.coerceAtLeast(1))
        } catch (_: RuntimeException) {
            broken[frame] = true
            return null
        }
        decoded[s][frame] = b
        held += b.byteCount
        while (held > DECODED_CACHE_BYTES && dropOldest(b)) Unit
        return b
    }

    private fun slot(px: Int): Int {
        for (i in 0 until MAX_SIZES) if (sizes[i] == px) return i
        for (i in 0 until MAX_SIZES) if (sizes[i] == 0) { sizes[i] = px; return i }
        // More sizes than a scene uses: start the first one over
        clear(0)
        sizes[0] = px
        return 0
    }

    // Lets go of the least recently drawn bitmap other than keep; false when there is none
    private fun dropOldest(keep: Bitmap): Boolean {
        var bs = -1
        var bf = -1
        for (s in 0 until MAX_SIZES) for (f in bytes.indices) {
            val b = decoded[s][f] ?: continue
            if (b !== keep && (bs < 0 || lastDrawn[s][f] < lastDrawn[bs][bf])) { bs = s; bf = f }
        }
        if (bs < 0) return false
        held -= decoded[bs][bf]!!.byteCount
        decoded[bs][bf] = null
        return true
    }

    private fun clear(s: Int) {
        for (f in bytes.indices) decoded[s][f]?.let { held -= it.byteCount; decoded[s][f] = null }
    }

    private companion object {
        const val MAX_SIZES = 4
        // Measured 2026-10-30: under 2% late frames with it, up to a 600-frame scene, so no decoding ahead
        const val DECODED_CACHE_BYTES = 8L * 1024 * 1024
    }
}

class FrameScene(val id: String, val file: SceneFile, val art: FrameArt)

// The frames a frame scene can show, from all down to the fewest
data class FrameRange(val frames: Int, val fewest: Int)

fun SceneFile.frameRange() = FrameRange(shownFrames(), fewestFrames())

// A bundled test scene: its id, name, and the frames it can show
class LabScene(val id: String, val name: String, val range: FrameRange)

object FrameScenes {
    private const val DIR = "scenes"
    // The frame scenes that ship in every build, such as the baby (SceneChoice.frames names the folder)
    const val BUILT_IN_DIR = "builtin"
    private const val CHECK_PX = 32

    // The test scenes bundled in this build (none in release)
    fun labScenes(context: Context): List<LabScene> =
        (context.assets.list(DIR) ?: emptyArray()).sorted().mapNotNull { id ->
            runCatching {
                val parsed = parseScene(context.assets.open("$DIR/$id/scene.json").bufferedReader().use { it.readText() })
                (parsed as? ParsedScene.Ok)?.scene?.let { LabScene(id, it.name, it.frameRange()) }
            }.getOrNull()
        }

    // A test scene from the assets; throws when its scene.json has problems or a frame is missing
    @WorkerThread
    fun lab(context: Context, id: String): FrameScene = fromAssets(context, "$DIR/$id", "lab:$id")

    // A built-in frame scene from the assets; throws as lab does
    @WorkerThread
    fun builtIn(context: Context, id: String): FrameScene = fromAssets(context, "$BUILT_IN_DIR/$id", "builtin:$id")

    // A built-in frame scene's scene.json, or null when it won't read
    @WorkerThread
    fun builtInFile(context: Context, id: String): SceneFile? = runCatching {
        (parseScene(context.assets.open("$BUILT_IN_DIR/$id/scene.json").bufferedReader().use { it.readText() }) as? ParsedScene.Ok)?.scene
    }.getOrNull()

    private fun fromAssets(context: Context, dir: String, sceneId: String): FrameScene {
        val assets = context.assets
        val text = assets.open("$dir/scene.json").bufferedReader().use { it.readText() }
        val scene = when (val parsed = parseScene(text)) {
            is ParsedScene.Ok -> parsed.scene
            is ParsedScene.Bad -> error("Scene $sceneId: ${parsed.problems.first()}")
        }
        val bytes = Array(scene.frames.size) { i -> assets.open("$dir/${scene.frames[i]}").use { it.readBytes() } }
        return playable(sceneId, scene, bytes)
    }

    // An installed frame pack; throws when its scene.json has gone bad or a frame is missing
    @WorkerThread
    fun pack(store: PackStore, pack: InstalledPack): FrameScene {
        val id = pack.localId
        val scene = store.scene(id) ?: error("Pack $id: no scene")
        val bytes = Array(scene.frames.size) { i -> (store.file(id, scene.frames[i]) ?: error("Pack $id: no ${scene.frames[i]}")).readBytes() }
        return playable("pack:$id", scene, bytes)
    }

    // Every frame decodes once here, off the main thread, so a broken one fails the scene (the cat stands
    // in) instead of failing a draw
    private fun playable(id: String, scene: SceneFile, bytes: Array<ByteArray>): FrameScene {
        bytes.forEachIndexed { i, b ->
            runCatching { SceneArt.decodeBytes(b, CHECK_PX).recycle() }.onFailure { error("Scene $id: frame ${scene.frames[i]} won't decode") }
        }
        return FrameScene(id, scene, FrameArt(bytes))
    }
}
