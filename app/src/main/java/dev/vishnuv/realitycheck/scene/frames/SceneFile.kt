package dev.vishnuv.realitycheck.scene.frames

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

// A frame scene's scene.json: the whole animation as data. The player knows nothing about any one scene;
// what shows when comes from here, today's count and the limit. Frames are pictures in the same folder or
// pack, named in `frames`; a frame's id is its index there. Clips are runs of frame ids at a frame rate;
// repeating an id holds that picture. Whether a clip loops comes from its role: idle and in-flight clips
// loop, everything else plays once. weights: how much each frame matters, 1 to 100, for showing fewer
// frames (FramesShown.kt); none means every frame is 100.
@Serializable
data class SceneFile(
    val format: Int,
    val name: String,
    val frames: List<String>,
    val weights: List<Int>? = null,
    val clips: Map<String, Clip>,
    val stages: List<Stage>,
    val box: StageBox = StageBox(),
    @SerialName("throw") val toss: Throw? = null,
    val about: About? = null,
)

@Serializable
data class Clip(val frames: List<Int>, val fps: Float)

// A stage of the day, from a fraction of the limit; the last starts at the limit (the end). enter plays
// instead of hit when a hit moves the victim into this stage.
@Serializable
data class Stage(val from: Float, val idle: String, val hit: String? = null, val enter: String? = null)

// The square the victim's frames cover, in widget widths: its side, and where the widget's top-left sits in it
@Serializable
data class StageBox(val size: Float = 1f, val widgetX: Float = 0f, val widgetY: Float = 0f)

@Serializable
data class Throw(val edges: List<Side> = Side.entries, val thrower: Thrower? = null, val thrown: Thrown, val after: After? = null)

@Serializable
enum class Side { LEFT, RIGHT, TOP, BOTTOM }

// size in widget widths; faces: which way the thrower's art looks (it is mirrored to face the victim);
// release: the position in its clip's frames where the thrown thing leaves
@Serializable
data class Thrower(val clip: String, val size: Float, val faces: Faces = Faces.NONE, val release: Int)

@Serializable
enum class Faces { LEFT, RIGHT, NONE }

// size in widget widths; to: where it lands, as fractions of the stage square; lift: how far the path
// arcs up, as a fraction of its length; turns: the art (pointing right) turns to follow the path
@Serializable
data class Thrown(val clip: String, val size: Float, val to: Point, val lift: Float = 0f, val ms: Int, val turns: Boolean = false)

@Serializable
data class Point(val x: Float, val y: Float)

// After landing, the thrown thing goes (dx, dy) stage widths from the hit point, playing clip once (or
// its thrown clip if none), then is gone. No after: it vanishes on landing.
@Serializable
data class After(val clip: String? = null, val dx: Float, val dy: Float, val lift: Float = 0f, val ms: Int)

@Serializable
data class About(val description: String? = null, val madeBy: String? = null)

// Scene files come from AIs and other people: extra fields are ignored rather than refused
val sceneJson = Json { ignoreUnknownKeys = true; encodeDefaults = false }

sealed interface ParsedScene {
    data class Ok(val scene: SceneFile) : ParsedScene
    data class Bad(val problems: List<String>) : ParsedScene
}

// Measured 2026-10-30: a 300-frame scene held about 51 MB more than the car on the Pixel 8, 600 about 64 MB
const val MAX_FRAMES = 300

fun parseScene(text: String): ParsedScene {
    val scene = try {
        // Some editors start a saved file with a byte order mark
        sceneJson.decodeFromString(SceneFile.serializer(), text.removePrefix("\uFEFF"))
    } catch (e: SerializationException) {
        return ParsedScene.Bad(listOf(str(R.string.scene_file_not_a_scene_file, e.message.orEmpty().take(200))))
    } catch (e: IllegalArgumentException) {
        return ParsedScene.Bad(listOf(str(R.string.scene_file_not_a_scene_file, e.message.orEmpty().take(200))))
    }
    val problems = scene.problems()
    return if (problems.isEmpty()) ParsedScene.Ok(scene) else ParsedScene.Bad(problems)
}

// Structure only: references resolve, numbers are in range, counts are under the caps. Never what it shows.
fun SceneFile.problems(): List<String> {
    val out = mutableListOf<String>()
    if (format != 1) out += "format $format: only format 1 is played"
    if (name.length !in 1..60) out += "name: 1 to 60 characters"
    else if (name.isBlank()) out += "name: blank"

    if (frames.size !in 1..MAX_FRAMES) out += "frames: 1 to $MAX_FRAMES, not ${frames.size}"
    frames.forEach { if (!FRAME_NAME.matches(it)) out += "frame \"$it\": not a flat .webp name (a-z, 0-9, _ and -)" }
    frames.groupBy { it }.filter { it.value.size > 1 }.keys.forEach { out += "frame \"$it\": listed more than once" }
    weights?.let { w ->
        if (w.size != frames.size) out += "weights: one per frame (${frames.size}), not ${w.size}"
        w.withIndex().filter { it.value !in 1..MAX_WEIGHT }.forEach { out += "weights: frame ${it.index}'s weight ${it.value} is not 1 to $MAX_WEIGHT" }
    }

    for ((name, clip) in clips) {
        if (!CLIP_NAME.matches(name)) out += "clip \"$name\": names use A-Z, a-z, 0-9, _ and -"
        if (clip.frames.size !in 1..MAX_FRAMES) out += "clip \"$name\": 1 to $MAX_FRAMES entries, not ${clip.frames.size}"
        clip.frames.filter { it !in frames.indices }.distinct().forEach { out += "clip \"$name\": frame $it does not exist" }
        if (clip.fps !in 1f..60f) out += "clip \"$name\": fps ${clip.fps} is not 1 to 60"
    }
    fun clip(owner: String, name: String?) {
        if (name != null && name !in clips) out += str(R.string.scene_file_clip_does_not_exist, owner, name)
    }

    if (stages.size !in 2..64) out += "stages: 2 to 64, not ${stages.size}"
    stages.firstOrNull()?.let { if (it.from != 0f) out += "stage 0: must start at 0, not ${it.from}" }
    stages.lastOrNull()?.let { if (stages.size > 1 && it.from != 1f) out += "stage ${stages.lastIndex}: the last stage must start at 1, not ${it.from}" }
    stages.zipWithNext().forEachIndexed { i, (a, b) -> if (b.from <= a.from) out += "stage ${i + 1}: must start after stage $i (${b.from} <= ${a.from})" }
    stages.forEachIndexed { i, s ->
        clip("stage $i idle", s.idle)
        clip("stage $i hit", s.hit)
        clip("stage $i enter", s.enter)
    }

    with(box) {
        if (size !in 1f..3.3f) out += "box: size $size is not 1 to 3.3"
        if (widgetX !in 0f..0.5f || widgetY !in 0f..0.7f) out += "box: the widget must sit 0 to 0.5 from the left and 0 to 0.7 from the top"
        if (widgetX + 1 > size + EPS || widgetY + 1 > size + EPS) out += "box: the widget must fit inside it"
        if (size - widgetX > 2 + EPS || size - widgetY > 1.6f + EPS) out += "box: reaches past the target window (at most 2 widths right and 1.6 below the widget's left and top)"
    }

    toss?.let { t ->
        if (t.edges.isEmpty() || t.edges.toSet().size != t.edges.size) out += "throw: edges must be one or more different sides"
        t.thrower?.let { h ->
            clip("thrower", h.clip)
            if (h.size !in 0.1f..1.5f) out += "thrower: size ${h.size} is not 0.1 to 1.5"
            clips[h.clip]?.let { c -> if (h.release !in c.frames.indices) out += "thrower: release ${h.release} is not a position in clip \"${h.clip}\"" }
        }
        with(t.thrown) {
            clip("thrown", clip)
            if (size !in 0.05f..1f) out += "thrown: size $size is not 0.05 to 1"
            if (to.x !in 0f..1f || to.y !in 0f..1f) out += "thrown: to must be within the stage square (0 to 1)"
            if (lift !in 0f..1f) out += "thrown: lift $lift is not 0 to 1"
            if (ms !in 100..10_000) out += "thrown: ms $ms is not 100 to 10000"
        }
        t.after?.let { a ->
            clip("after", a.clip)
            if (a.ms !in 100..10_000) out += "after: ms ${a.ms} is not 100 to 10000"
            if (a.lift !in 0f..1f) out += "after: lift ${a.lift} is not 0 to 1"
            if (a.dx !in -2f..2f || a.dy !in -2f..2f) out += "after: dx and dy must be -2 to 2"
        }
    }
    return out
}

private val FRAME_NAME = Regex("""[a-z0-9][a-z0-9_-]{0,39}\.webp""")
private val CLIP_NAME = Regex("""[A-Za-z0-9_-]{1,40}""")
private const val EPS = 1e-4f
