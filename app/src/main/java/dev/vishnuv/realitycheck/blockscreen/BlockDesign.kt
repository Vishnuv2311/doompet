package dev.vishnuv.realitycheck.blockscreen

import kotlinx.serialization.SerialName
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.random.Random

/** The eight fonts, in the order the editor's chips show them. */
enum class DesignFont { BOLD, REGULAR, SERIF, SERIF_BOLD, ITALIC, SCRIPT, IMPACT, TYPEWRITER }

/** The "A" button cycles in this order. */
enum class Pill { NONE, SOLID, TRANSLUCENT }

/** The align button cycles in this order. */
enum class Align { CENTER, START, END }

@Serializable
sealed interface Background {
    @Serializable @SerialName("colour")
    data class Colour(val argb: Int) : Background

    @Serializable @SerialName("photo")
    data class Photo(val file: String = PHOTO_FILE) : Background
}

/**
 * One piece of text. [cx] and [cy] are the centre as fractions of the canvas width and height; the
 * base text size is [BASE_TEXT] times the canvas width, times [scale]. [rotation] is in degrees.
 */
@Serializable
data class TextLayer(
    val id: String,
    val text: String,
    val argb: Int,
    val font: DesignFont,
    val pill: Pill,
    val align: Align,
    val cx: Float,
    val cy: Float,
    val scale: Float,
    val rotation: Float,
)

/** [aspect] is the saved canvas's width / height; the layers live inside a box of that shape. */
@Serializable
data class BlockDesign(
    val version: Int = 1,
    val aspect: Float,
    val background: Background,
    val layers: List<TextLayer>,
)

const val PHOTO_FILE = "photo.jpg"
const val BASE_TEXT = 0.085f
const val MAX_LAYERS = 30
const val MAX_CHARS = 300
const val MIN_SCALE = 0.3f
const val MAX_SCALE = 6f

/** A saved canvas shape outside this width / height range is refused as untrusted input. */
const val MIN_ASPECT = 0.2f
const val MAX_ASPECT = 5f

private const val POSITION_MIN = -0.5f
private const val POSITION_MAX = 1.5f

private fun rgb(hex: Long): Int = (0xFF000000L or hex).toInt()

/** The background colours of the approved mockup, in its order, white last. */
val PALETTE: List<Int> = listOf(
    rgb(0x8BA446), rgb(0x26C4DC), rgb(0x57C9FF), rgb(0x5696FF), rgb(0x7ACBA5), rgb(0x53C255),
    rgb(0xB6B327), rgb(0xF0B330), rgb(0xFF8A8C), rgb(0xE5675D), rgb(0xA62C71), rgb(0x8294CA),
    rgb(0xAE8774), rgb(0x7E90A3), rgb(0x243640), rgb(0x000000), rgb(0xFFFFFF),
)

private val WHITE = rgb(0xFFFFFF)

private val designJson = Json {
    ignoreUnknownKeys = true
    classDiscriminator = "type"
    encodeDefaults = true
}

fun BlockDesign.toJson(): String = designJson.encodeToString(this)

/**
 * Reads a design, or null for bad JSON, a version other than 1 or an aspect outside [MIN_ASPECT, MAX_ASPECT], so a broken file means "no
 * design". Out-of-range values are clamped and blank layers dropped rather than refused.
 */
fun parseDesign(json: String): BlockDesign? {
    val design = try {
        designJson.decodeFromString<BlockDesign>(json)
    } catch (_: SerializationException) {
        return null
    } catch (_: IllegalArgumentException) {
        return null
    }
    if (design.version != 1) return null
    if (!design.aspect.isFinite() || design.aspect < MIN_ASPECT || design.aspect > MAX_ASPECT) return null
    return design.copy(
        layers = design.layers
            .map { it.copy(
                text = it.text.take(MAX_CHARS),
                cx = it.cx.coerceIn(POSITION_MIN, POSITION_MAX),
                cy = it.cy.coerceIn(POSITION_MIN, POSITION_MAX),
                scale = it.scale.coerceIn(MIN_SCALE, MAX_SCALE),
            ) }
            .filter { it.text.isNotBlank() }
            .take(MAX_LAYERS),
    )
}

/**
 * A fresh design: one palette colour (never white, which the mockup also skips) and no text. The aspect is
 * clamped to what [parseDesign] reads back, so a very wide window's design isn't lost.
 */
fun newDesign(aspect: Float, random: Random): BlockDesign {
    val colours = PALETTE.filter { it != WHITE }
    return BlockDesign(aspect = aspect.coerceIn(MIN_ASPECT, MAX_ASPECT), background = Background.Colour(colours[random.nextInt(colours.size)]), layers = emptyList())
}
