package dev.vishnuv.realitycheck.pack

import dev.vishnuv.realitycheck.scene.frames.After
import dev.vishnuv.realitycheck.scene.frames.Clip
import dev.vishnuv.realitycheck.scene.frames.Point
import dev.vishnuv.realitycheck.scene.frames.SceneFile
import dev.vishnuv.realitycheck.scene.frames.Stage
import dev.vishnuv.realitycheck.scene.frames.Throw
import dev.vishnuv.realitycheck.scene.frames.Thrown

// Your AI's scenes share one plan, so the user's AI only draws pictures and never writes JSON. A set is 9 pictures:
// the thing at 4 levels of damage with a hit pose for the first 3, its end, and what's thrown. MORE adds a second
// set: the same 9 moved a little, which become idle loops, harder hits and a spinning throw.
enum class SceneSize(val sets: Int) {
    NORMAL(1), MORE(2);

    val frames: Int get() = sets * SET_PICTURES
}

const val SET_PICTURES = 9

// What each picture of a set shows, in order: the user's AI is told these, and plainScene expects them
enum class Cell { CALM, HIT_0, DENTED, HIT_1, BROKEN, HIT_2, WRECKED, END, THROWN }

fun plainScene(name: String, size: SceneSize): SceneFile {
    fun a(c: Cell) = c.ordinal
    fun b(c: Cell) = SET_PICTURES + c.ordinal
    fun hold(c: Cell) = Clip(listOf(a(c)), 1f)
    fun breathe(c: Cell, fps: Float = 3f) = Clip(listOf(a(c), a(c), a(c), b(c)), fps)
    fun hit(pose: Cell, back: Cell, harder: Boolean) = Clip(listOf(if (harder) b(pose) else a(pose), a(pose), a(pose), a(back)), 8f)
    val more = size == SceneSize.MORE
    val clips = mapOf(
        "calm" to if (more) breathe(Cell.CALM) else hold(Cell.CALM),
        "dented" to if (more) breathe(Cell.DENTED) else hold(Cell.DENTED),
        "broken" to if (more) breathe(Cell.BROKEN) else hold(Cell.BROKEN),
        "wrecked" to if (more) Clip(listOf(a(Cell.WRECKED), a(Cell.WRECKED), b(Cell.WRECKED)), 3f) else hold(Cell.WRECKED),
        "end" to if (more) breathe(Cell.END, 2f) else hold(Cell.END),
        "hit0" to hit(Cell.HIT_0, Cell.CALM, more),
        "hit1" to hit(Cell.HIT_1, Cell.DENTED, more),
        "hit2" to hit(Cell.HIT_2, Cell.BROKEN, more),
        "falling" to Clip(listOf(if (more) b(Cell.HIT_2) else a(Cell.HIT_2), a(Cell.HIT_2), a(Cell.WRECKED)), 6f),
        "death" to Clip(
            if (more) listOf(b(Cell.WRECKED), a(Cell.WRECKED), a(Cell.END), b(Cell.END), a(Cell.END))
            else listOf(a(Cell.WRECKED), a(Cell.WRECKED), a(Cell.END)),
            4f,
        ),
        "thrown" to if (more) Clip(listOf(a(Cell.THROWN), b(Cell.THROWN)), 8f) else hold(Cell.THROWN),
    )
    return SceneFile(
        format = 1,
        name = name,
        frames = (0 until size.frames).map { "f%03d.webp".format(it) },
        // The second set only adds motion, so it goes first when the user shows fewer frames
        weights = if (more) List(SET_PICTURES) { 100 } + List(SET_PICTURES) { 40 } else null,
        clips = clips,
        stages = listOf(
            Stage(0f, "calm", "hit0"),
            Stage(0.25f, "dented", "hit1", enter = "hit1"),
            Stage(0.5f, "broken", "hit2", enter = "hit2"),
            Stage(0.8f, "wrecked", enter = "falling"),
            Stage(1f, "end", enter = "death"),
        ),
        toss = Throw(
            thrown = Thrown("thrown", 0.22f, Point(0.5f, 0.55f), lift = 0.25f, ms = 650),
            after = After(dx = 0.3f, dy = 0.35f, lift = 0.1f, ms = 300),
        ),
    )
}

// The scene's name from the user's words: their first sentence, up to 40 characters, or a stand-in
fun sceneNameFrom(words: String, fallback: String): String {
    val first = words.trim().split(Regex("""(?<=[.!?])\s+|\n""")).firstOrNull().orEmpty().trim().trimEnd('.', '!', '?')
    val cut = if (first.length <= 40) first else first.take(40).substringBeforeLast(' ').ifBlank { first.take(40) }
    return cut.replaceFirstChar { it.uppercaseChar() }.ifBlank { fallback }
}
