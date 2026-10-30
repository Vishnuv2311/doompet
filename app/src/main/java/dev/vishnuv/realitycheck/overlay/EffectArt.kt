package dev.vishnuv.realitycheck.overlay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import androidx.annotation.WorkerThread
import dev.vishnuv.realitycheck.scene.living.Sprite
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// One small square bitmap per effect sprite, drawn once: emoji for the things a picture says best,
// shapes for dust, smoke, sparks, stars and Zzz (the lab's makeProcs). Particles scale them as they draw.
class EffectArt private constructor(private val bitmaps: Array<Bitmap>) {
    operator fun get(sprite: Sprite): Bitmap = bitmaps[sprite.ordinal]

    companion object {
        private const val PX = 96

        @Volatile private var made: EffectArt? = null

        // Made once, on the first scene's background decode, and shared by every overlay after
        @WorkerThread
        fun shared(): EffectArt = made ?: synchronized(this) { made ?: create().also { made = it } }

        private fun create(): EffectArt = EffectArt(Array(Sprite.entries.size) { draw(Sprite.entries[it]) })

        private fun draw(sprite: Sprite): Bitmap {
            val bitmap = Bitmap.createBitmap(PX, PX, Bitmap.Config.ARGB_8888)
            val c = Canvas(bitmap)
            val p = PX.toFloat()
            when (sprite) {
                Sprite.DUST -> puff(c, p, Color.rgb(214, 200, 178))
                Sprite.SMOKE_LIGHT -> puff(c, p, Color.rgb(245, 245, 245))
                Sprite.SMOKE_GREY -> puff(c, p, Color.rgb(140, 140, 146))
                Sprite.SMOKE_BLACK -> puff(c, p, Color.rgb(36, 34, 34))
                Sprite.SPARK -> star(c, p, 8, 0.12f, 0.44f, 0f, Color.parseColor("#fff6c8"), Color.parseColor("#ffb300"), 0.04f)
                Sprite.STAR -> star(c, p, 10, 0.18f, 0.42f, (-PI / 2).toFloat(), Color.parseColor("#ffd23f"), Color.parseColor("#8a5a00"), 0.05f)
                Sprite.Z -> letterZ(c, p)
                Sprite.SWEAT -> emoji(c, p, "💦")
                Sprite.FEATHER -> emoji(c, p, "🪶")
                Sprite.BANG -> emoji(c, p, "❗")
                Sprite.FLAME -> emoji(c, p, "🔥")
                Sprite.FLAG -> emoji(c, p, "🏳️")
                Sprite.TOMBSTONE -> emoji(c, p, "🪦")
                Sprite.TEAR -> emoji(c, p, "💧")
                Sprite.SKULL -> emoji(c, p, "💀")
                Sprite.BOLT -> emoji(c, p, "⚡")
            }
            return bitmap
        }

        // Four soft blobs, like the lab's puff
        private fun puff(c: Canvas, p: Float, color: Int) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val r = Color.red(color); val g = Color.green(color); val b = Color.blue(color)
            for ((x, y, rr) in listOf(Triple(0.5f, 0.56f, 0.34f), Triple(0.36f, 0.5f, 0.24f), Triple(0.64f, 0.48f, 0.26f), Triple(0.5f, 0.38f, 0.24f))) {
                paint.shader = RadialGradient(
                    x * p, y * p, rr * p,
                    intArrayOf(Color.argb(242, r, g, b), Color.argb(140, r, g, b), Color.argb(0, r, g, b)),
                    floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP,
                )
                c.drawCircle(x * p, y * p, rr * p, paint)
            }
        }

        private fun star(c: Canvas, p: Float, points: Int, inner: Float, outer: Float, start: Float, fill: Int, stroke: Int, width: Float) {
            val path = Path()
            for (i in 0 until points) {
                val a = start + i * 2 * PI.toFloat() / points
                val r = (if (i % 2 == 1) inner else outer) * p
                val x = p / 2 + cos(a) * r
                val y = p / 2 + sin(a) * r
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fill; style = Paint.Style.FILL }
            c.drawPath(path, paint)
            paint.apply { color = stroke; style = Paint.Style.STROKE; strokeWidth = p * width; strokeJoin = Paint.Join.ROUND }
            c.drawPath(path, paint)
        }

        private fun letterZ(c: Canvas, p: Float) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = p * 0.72f; textAlign = Paint.Align.CENTER; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val y = p / 2 - (paint.descent() + paint.ascent()) / 2
            paint.apply { style = Paint.Style.STROKE; strokeWidth = p * 0.09f; strokeJoin = Paint.Join.ROUND; color = Color.parseColor("#1f2a44") }
            c.drawText("Z", p / 2, y, paint)
            paint.apply { style = Paint.Style.FILL; color = Color.parseColor("#d6e4ff") }
            c.drawText("Z", p / 2, y, paint)
        }

        private fun emoji(c: Canvas, p: Float, text: String) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = p * 0.8f; textAlign = Paint.Align.CENTER }
            c.drawText(text, p / 2, p / 2 - (paint.descent() + paint.ascent()) / 2, paint)
        }
    }
}
