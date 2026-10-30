package dev.vishnuv.realitycheck.overlay

import android.content.Context
import android.graphics.Bitmap
import androidx.annotation.WorkerThread
import dev.vishnuv.realitycheck.scene.living.BodyShape
import dev.vishnuv.realitycheck.scene.living.GridBody
import dev.vishnuv.realitycheck.scene.living.LivingInfo
import dev.vishnuv.realitycheck.scene.living.Recipe
import dev.vishnuv.realitycheck.scene.living.StaysMode
import dev.vishnuv.realitycheck.scene.living.checkLogic
import dev.vishnuv.realitycheck.scene.living.clamped
import dev.vishnuv.realitycheck.scene.living.livingJson
import java.io.FileNotFoundException

// A living scene's images, decoded once at about the size they are drawn. Every look is a square the
// size of the widget; the optional ones are null when the scene has none.
class LivingArt(
    val victim: Bitmap,
    val woken: Bitmap?,
    val hurt: Bitmap?,
    val final: Bitmap?,
    val thrown: Bitmap,
    val mark: Bitmap?,
    val stays: Bitmap?,
    val thrower: Bitmap?,
)

// id: steady across runs, so marks land in the same places after a restart. effects: shared by every scene.
class LivingScene(val id: String, val recipe: Recipe, val art: LivingArt, val body: BodyShape, val info: LivingInfo, val effects: EffectArt)

object LivingScenes {
    private const val DIR = "living"
    private const val MASK = 64

    // The Motion Lab's test scenes bundled in this build (none in release): id and chip label
    fun labIds(context: Context): List<Pair<String, String>> =
        (context.assets.list(DIR) ?: emptyArray()).sorted().mapNotNull { id ->
            runCatching { id to context.assets.open("$DIR/$id/label.txt").bufferedReader().use { it.readText().trim() } }.getOrNull()
        }

    // A test scene from the assets; throws when a required file is missing or broken
    @WorkerThread
    fun lab(context: Context, id: String, widgetPx: Int): LivingScene {
        val assets = context.assets
        val text = assets.open("$DIR/$id/recipe.json").bufferedReader().use { it.readText() }
        // Like any recipe from outside the code: kept in range and checked against the physical world
        val raw = livingJson.decodeFromString(Recipe.serializer(), text).clamped()
        fun image(slot: String, px: Int): Bitmap? = try {
            SceneArt.decodeAsset(assets, "$DIR/$id/$slot.webp", px)
        } catch (_: FileNotFoundException) {
            null
        }
        val victim = image("victim", widgetPx) ?: error("No victim image")
        val body = mask(victim)
        val recipe = checkLogic(raw, "", body).recipe
        val stays = if (recipe.stays.mode == StaysMode.NONE) null else image("stays", (widgetPx * 0.5f).toInt())
        val art = LivingArt(
            victim = victim,
            woken = image("woken", widgetPx),
            hurt = image("hurt", widgetPx),
            final = image("final", widgetPx),
            thrown = image("thrown", (widgetPx * 0.5f).toInt()) ?: error("No thrown image"),
            mark = image("mark", (widgetPx * 0.4f).toInt()),
            stays = stays,
            thrower = image("thrower", (widgetPx * 0.75f).toInt()),
        )
        val info = LivingInfo(
            hasWoken = art.woken != null, hasHurt = art.hurt != null, hasFinal = art.final != null,
            staysArtHeight = stays?.let { visible(it).height } ?: 1f,
            staysArtOffsetY = stays?.let { visible(it).offsetY } ?: 0f,
            hasThrower = art.thrower != null,
            hasStays = stays != null,
        )
        return LivingScene("lab:$id", recipe, art, body, info, EffectArt.shared())
    }

    // The victim's alpha on a 64 px grid, like the lab's mask
    private fun mask(victim: Bitmap): BodyShape {
        val small = Bitmap.createScaledBitmap(victim, MASK, MASK, true)
        val pixels = IntArray(MASK * MASK)
        small.getPixels(pixels, 0, MASK, 0, 0, MASK, MASK)
        if (small !== victim) small.recycle()
        return GridBody(MASK, IntArray(pixels.size) { pixels[it] ushr 24 })
    }

    private class Visible(val height: Float, val offsetY: Float)

    // The art's visible height, and how far its centre sits below the square's, as fractions of its square
    private fun visible(art: Bitmap): Visible {
        val w = art.width
        val h = art.height
        val row = IntArray(w)
        var top = -1
        var bottom = -1
        for (y in 0 until h) {
            art.getPixels(row, 0, w, 0, y, w, 1)
            if (row.any { it ushr 24 > 90 }) { if (top < 0) top = y; bottom = y }
        }
        if (top < 0) return Visible(1f, 0f)
        val side = maxOf(w, h).toFloat()
        return Visible((bottom - top + 1f) / side, ((top + bottom + 1f) / 2 - h / 2f) / side)
    }
}
