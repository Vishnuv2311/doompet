package dev.vishnuv.realitycheck.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import dev.vishnuv.realitycheck.scene.living.After
import dev.vishnuv.realitycheck.scene.living.Colour
import dev.vishnuv.realitycheck.scene.living.Effect
import dev.vishnuv.realitycheck.scene.living.Ending
import dev.vishnuv.realitycheck.scene.living.Geometry
import dev.vishnuv.realitycheck.scene.living.LivingSim
import dev.vishnuv.realitycheck.scene.living.Look
import dev.vishnuv.realitycheck.scene.living.Sprite
import dev.vishnuv.realitycheck.scene.living.StaysMode
import dev.vishnuv.realitycheck.scene.living.easeOutBack
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Draws a living scene's victim in the target window around the widget, in the lab's draw order: what
// lies on the ground, the body (composed in its own square so marks and colour stay on it), what sits on
// top, then the effects. Everything is in screen px; the window's origin is (originX, originY).
@SuppressLint("ViewConstructor")
class LivingTargetView(
    context: Context,
    private val scene: LivingScene,
    private val sim: LivingSim,
    private val geo: Geometry,
    private val effects: EffectArt,
    private val originX: Float,
    private val originY: Float,
) : View(context) {
    private val art = scene.art
    private val recipe = scene.recipe
    private val W = geo.widgetPx
    private val n = W.toInt().coerceAtLeast(1)
    private val bodyBitmap = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
    private val bodyCanvas = Canvas(bodyBitmap)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val atop = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP) }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clear = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
    private val dst = RectF()
    private val src = Rect()
    private val matrix = Matrix()
    private val values = FloatArray(9)
    // Desaturation steps for a greying body, made once
    private val greys = Array(GREY_STEPS + 1) { ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1f - it / GREY_STEPS.toFloat()) }) }
    private val shadow = radial(Color.argb(82, 0, 0, 0))
    private val glow = radial(Color.argb(140, 255, 120, 190))
    private val redness = recipe.damage.color?.let { runCatching { Color.parseColor(it) }.getOrNull() }
        ?.takeIf { recipe.damage.redness }?.let { radial(Color.argb(107, Color.red(it), Color.green(it), Color.blue(it))) }
    private val ghost = if (recipe.finale.then == After.GHOST) ghostOf(art.victim) else null
    private val residueArt = art.stays ?: art.thrown
    // Marks per damage point, for the redness under them
    private val zoneX = FloatArray(MAX_ZONES)
    private val zoneY = FloatArray(MAX_ZONES)
    private val zoneN = IntArray(MAX_ZONES)
    private val zoneW = FloatArray(MAX_ZONES)

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    // Time of the frame being drawn, set by the overlay before invalidate
    var nowMs = 0L

    override fun onDraw(canvas: Canvas) {
        canvas.save()
        canvas.translate(-originX, -originY)
        val pose = sim.pose
        val bb = scene.body.bounds

        canvas.save()
        canvas.translate(pose.shakeX, pose.shakeY)
        if (recipe.idle.effect == Effect.GLOW && !sim.final) {
            bodyPoint(0.5f, 0.5f)
            val a = (0.6f + 0.25f * sin(sim.gameTime / 1000f * TAU / 2.2f) * sim.amplitude) * (1 - sim.damage)
            drawSquare(canvas, glow, px, py, W * 1.24f, 0f, a)
        }
        val cx = geo.boxX + W * (bb.left + bb.right) / 2
        val ground = geo.boxY + W * bb.bottom
        val rx = W * (bb.right - bb.left) * 0.42f
        dst.set(cx - rx, ground - W * 0.045f, cx + rx, ground + W * 0.045f)
        paint.alpha = 255
        canvas.drawBitmap(shadow, null, dst, paint)
        if (sim.final && recipe.finale.transition == Ending.FLATTEN) {
            val q = sim.finaleProgress
            if (q > 0) {
                fill.color = Color.rgb(150, 150, 162); fill.alpha = (0.75f * q * 255).toInt()
                val r = W * 0.5f * q + W * 0.1f
                dst.set(cx - r, ground - W * 0.01f - W * 0.07f, cx + r, ground - W * 0.01f + W * 0.07f)
                canvas.drawOval(dst, fill)
            }
        }
        drawResidues(canvas, StaysMode.SCATTER, onBody = false)
        canvas.restore()

        if (bodyChanged()) composeBody()
        values[0] = sim.matrix.a; values[1] = sim.matrix.c; values[2] = sim.matrix.e
        values[3] = sim.matrix.b; values[4] = sim.matrix.d; values[5] = sim.matrix.f
        values[6] = 0f; values[7] = 0f; values[8] = 1f
        matrix.setValues(values)
        canvas.save()
        canvas.concat(matrix)
        drawBody(canvas)
        drawResidues(canvas, StaysMode.STACK_TOP, onBody = false)
        canvas.restore()

        canvas.save()
        canvas.translate(pose.shakeX, pose.shakeY)
        drawResidues(canvas, StaysMode.PILE, onBody = false)
        drawResidues(canvas, StaysMode.STACK_SIDE, onBody = false)
        drawFinalAmbient(canvas)
        if (!sim.final && recipe.hurt.effect == Effect.DIZZY && sim.hurtWeight > 0.5f) {
            bodyTop()
            val t = sim.gameTime / 1000f
            val a = (sim.hurtWeight * 2 - 1).coerceIn(0f, 1f)
            for (k in 0 until 2) {
                val ang = t * TAU / 1.6f + k * PI.toFloat()
                drawSquare(canvas, effects[Sprite.STAR], px + cos(ang) * W * 0.22f, py - W * 0.04f + sin(ang) * W * 0.05f, W * 0.11f, degrees(ang), a)
            }
        }
        canvas.restore()

        val parts = sim.particles
        for (i in 0 until parts.count) drawSquare(canvas, effects[parts.sprite(i)], parts.x(i), parts.y(i), parts.size(i), parts.rot(i), parts.alpha(i))
        canvas.restore()
    }

    // What the body square was last drawn from. Idle frames only move it, so it is drawn again only when one
    // of these changes or something on it is still growing in (most frames then cost one bitmap draw).
    private var drawnLook: Look? = null
    private var drawnMarks = -1
    private var drawnResidues = -1
    private var drawnHidden = false
    private var drawnTint = -1

    private fun bodyChanged(): Boolean {
        val tint = if (sim.final && recipe.finale.transition == Ending.FLATTEN) (sim.finaleProgress * 255).toInt() + 256 else (sim.damage * 255).toInt()
        val changed = !sim.bodySettled(nowMs) || drawnLook != sim.look || drawnMarks != sim.markCount ||
            drawnResidues != sim.residueCount || drawnHidden != sim.marksHidden || (recipe.perReel.colour != Colour.NONE || tint > 255) && drawnTint != tint
        drawnLook = sim.look; drawnMarks = sim.markCount; drawnResidues = sim.residueCount; drawnHidden = sim.marksHidden; drawnTint = tint
        return changed
    }

    // The body in its own square: the look, the day's colour, marks and stuck things, the flash
    private fun composeBody() {
        val c = bodyCanvas
        c.drawPaint(clear)
        val look = when (sim.look) {
            Look.VICTIM -> art.victim
            Look.WOKEN -> art.woken ?: art.victim
            Look.HURT -> art.hurt ?: art.victim
            Look.FINAL -> art.final ?: art.victim
        }
        var colour = recipe.perReel.colour
        var tint = sim.damage
        if (sim.final && recipe.finale.transition == Ending.FLATTEN) {
            tint = maxOf(if (colour == Colour.GREY) tint else 0f, sim.finaleProgress)
            colour = Colour.GREY
        }
        dst.set(0f, 0f, n.toFloat(), n.toFloat())
        paint.alpha = 255
        if (colour == Colour.GREY && tint > 0.01f) paint.colorFilter = greys[(tint * GREY_STEPS).toInt().coerceIn(0, GREY_STEPS)]
        c.drawBitmap(look, null, dst, paint)
        paint.colorFilter = null
        if (tint > 0.01f && (colour == Colour.SOOT || colour == Colour.BRUISE)) {
            atop.color = if (colour == Colour.SOOT) Color.argb((0.45f * tint * 255).toInt(), 30, 24, 20) else Color.argb((0.36f * tint * 255).toInt(), 128, 30, 90)
            c.drawRect(dst, atop)
        }
        if (!sim.marksHidden) {
            drawMarks(c)
            drawResidues(c, StaysMode.STICK, onBody = true)
            drawResidues(c, StaysMode.ANCHOR, onBody = true)
        }
        val flash = sim.flash
        if (flash > 0.01f) {
            atop.color = Color.argb((flash * 255).toInt(), 255, 255, 255)
            c.drawRect(0f, 0f, n.toFloat(), n.toFloat(), atop)
        }
        atop.alpha = 255
    }

    // Marks stay on the body: drawn on top of it only (SRC_ATOP), redness first where they gather
    private fun drawMarks(c: Canvas) {
        val count = sim.markCount
        if (count == 0) return
        val sz = recipe.damage.size / 0.18f
        if (redness != null) {
            zoneN.fill(0); zoneX.fill(0f); zoneY.fill(0f); zoneW.fill(0f)
            for (i in 0 until count) {
                val m = sim.mark(i)
                if (m.zone !in 0 until MAX_ZONES) continue
                zoneX[m.zone] += m.x; zoneY[m.zone] += m.y; zoneN[m.zone]++
                zoneW[m.zone] += ((sim.markScale(i, nowMs) - 0.3f) / 0.7f).coerceIn(0f, 1f)
            }
            for (z in 0 until MAX_ZONES) {
                if (zoneN[z] == 0) continue
                val w = zoneW[z]
                val r = n * (0.09f + 0.035f * minOf(w, 4f)) * sz
                atop.alpha = (255 * minOf(1f, w / 1.5f)).toInt()
                dst.set(zoneX[z] / zoneN[z] * n - r, zoneY[z] / zoneN[z] * n - r, zoneX[z] / zoneN[z] * n + r, zoneY[z] / zoneN[z] * n + r)
                c.drawBitmap(redness, null, dst, atop)
            }
            atop.alpha = 255
        }
        val mark = art.mark ?: return
        for (i in 0 until count) {
            val m = sim.mark(i)
            drawFitted(c, mark, m.x * n, m.y * n, m.size * n * sim.markScale(i, nowMs), degrees(m.rot), 1f, false, atop)
        }
    }

    // Residues of one mode: in the body square (onBody) or in screen px around the widget
    private fun drawResidues(c: Canvas, mode: StaysMode, onBody: Boolean) {
        if (recipe.stays.mode != mode) return
        val unit = if (onBody) n.toFloat() else W
        val ox = if (onBody) 0f else geo.boxX
        val oy = if (onBody) 0f else geo.boxY
        for (i in 0 until sim.residueCount) {
            val r = sim.residue(i)
            val x = ox + sim.residueX(i, nowMs) * unit
            val y = oy + sim.residueY(i, nowMs) * unit
            drawFitted(c, residueArt, x, y, r.size * unit * sim.residueScale(i, nowMs), degrees(sim.residueRot(i, nowMs)), 1f, false, paint)
        }
    }

    // The composed body; a swelling one is drawn in horizontal slices, wider around perReel.at (the lab's drawBody)
    private fun drawBody(c: Canvas) {
        paint.alpha = 255
        val warp = sim.pose.warp
        if (warp <= 0.001f) {
            dst.set(geo.boxX, geo.boxY, geo.boxX + W, geo.boxY + W)
            c.drawBitmap(bodyBitmap, null, dst, paint)
            return
        }
        val bb = scene.body.bounds
        val at = sim.pose.warpAt
        val pc = n * (at?.x ?: ((bb.left + bb.right) / 2))
        val top = at?.let { it.y - 0.3f } ?: bb.top
        val bottom = at?.let { it.y + 0.3f } ?: bb.bottom
        val scale = W / n
        for (i in 0 until WARP_SLICES) {
            val y0 = i * n / WARP_SLICES
            val y1 = (i + 1) * n / WARP_SLICES
            if (y1 <= y0) continue
            val u = (((y0 + y1) / 2f / n - top) / (bottom - top)).coerceIn(0f, 1f)
            val f = 1 + warp * sin(PI.toFloat() * u)
            src.set(0, y0, n, y1)
            dst.set(geo.boxX + (pc - pc * f) * scale, geo.boxY + y0 * scale, geo.boxX + (pc - pc * f + n * f) * scale, geo.boxY + y1 * scale)
            c.drawBitmap(bodyBitmap, src, dst, paint)
        }
    }

    // What shows after the end: a flame, stars, a white flag, sparks, a ghost or a tombstone (the lab's drawFinalAmbient)
    private fun drawFinalAmbient(c: Canvas) {
        if (!sim.final || sim.finaleProgress < 0.4f) return
        val at = recipe.finale.at
        val t = sim.gameTime / 1000f
        val frame = sim.frame
        when (recipe.finale.then) {
            After.FLAME -> {
                bodyPoint(at.x, at.y)
                val flicker = frame % 2 == 0
                drawSquare(c, effects[Sprite.FLAME], px + (if (flicker) 1 else -1) * W * 0.012f, py - W * 0.1f, W * 0.3f * if (flicker) 1f else 0.86f, 0f, 1f)
            }
            After.STARS -> {
                bodyTop()
                for (k in 0 until 3) {
                    val a = t * TAU / 1.3f + k * TAU / 3
                    drawSquare(c, effects[Sprite.STAR], px + cos(a) * W * 0.28f, py - W * 0.07f + sin(a) * W * 0.07f, W * 0.14f, degrees(a), 1f)
                }
            }
            After.FLAG -> drawSquare(c, effects[Sprite.FLAG], geo.boxX + at.x * W, geo.boxY + at.y * W, W * 0.34f, degrees(0.18f * sin(t * TAU / 0.9f)), 1f)
            After.SPARK -> if (frame % 3 != 0) {
                bodyPoint(at.x, at.y)
                drawSquare(c, effects[Sprite.BOLT], px, py, W * 0.2f, degrees((frame % 2) * 0.4f - 0.2f), 1f)
            }
            After.GHOST -> ghost?.let {
                // A pale copy of the victim rises out of it and fades, again and again
                val q = (sim.gameTime % 2600) / 2600f
                bodyTop()
                drawFitted(c, it, px + sin(q * TAU) * W * 0.06f, py - q * W * 0.5f, W * 0.6f, degrees(sin(q * TAU) * 0.12f), 0.6f * sin(PI.toFloat() * q), false, paint)
            }
            After.TOMBSTONE -> {
                val q = (sim.sinceSwapMs / 300f).coerceIn(0f, 1f)
                drawSquare(c, effects[Sprite.TOMBSTONE], geo.boxX + at.x * W, geo.boxY + at.y * W, W * 0.4f * easeOutBack(q), 0f, 1f)
            }
            After.SMOKE, After.NONE -> Unit
        }
    }

    // Scratch point for bodyPoint and bodyTop
    private var px = 0f
    private var py = 0f

    private fun bodyPoint(x: Float, y: Float) {
        val sx = geo.boxX + x * W
        val sy = geo.boxY + y * W
        px = sim.matrix.mapX(sx, sy); py = sim.matrix.mapY(sx, sy)
    }

    private fun bodyTop() {
        val b = scene.body.bounds
        var sumX = 0f
        var minY = Float.MAX_VALUE
        for (k in 0 until 4) {
            bodyPoint(if (k % 2 == 0) b.left else b.right, if (k < 2) b.top else b.bottom)
            sumX += px; minY = minOf(minY, py)
        }
        px = sumX / 4; py = minY
    }

    private fun drawSquare(c: Canvas, bitmap: Bitmap, x: Float, y: Float, size: Float, degrees: Float, alpha: Float) =
        drawFitted(c, bitmap, x, y, size, degrees, alpha, false, paint)

    private fun drawFitted(c: Canvas, bitmap: Bitmap, x: Float, y: Float, size: Float, degrees: Float, alpha: Float, flip: Boolean, p: Paint) {
        if (size <= 0f || alpha <= 0f) return
        p.alpha = (alpha * 255).toInt().coerceIn(0, 255)
        val k = size / maxOf(bitmap.width, bitmap.height)
        val hw = bitmap.width * k / 2
        val hh = bitmap.height * k / 2
        c.save()
        c.translate(x, y)
        if (degrees != 0f) c.rotate(degrees)
        if (flip) c.scale(-1f, 1f)
        dst.set(-hw, -hh, hw, hh)
        c.drawBitmap(bitmap, null, dst, p)
        c.restore()
        p.alpha = 255
    }

    private fun radial(color: Int): Bitmap {
        val px = 64
        val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(px / 2f, px / 2f, px / 2f, color, Color.argb(0, Color.red(color), Color.green(color), Color.blue(color)), Shader.TileMode.CLAMP)
        }
        Canvas(b).drawCircle(px / 2f, px / 2f, px / 2f, p)
        return b
    }

    private fun ghostOf(victim: Bitmap): Bitmap {
        val b = victim.copy(Bitmap.Config.ARGB_8888, true)
        Canvas(b).drawColor(Color.argb(209, 236, 244, 255), PorterDuff.Mode.SRC_ATOP)
        return b
    }

    private companion object {
        const val TAU = (2 * PI).toFloat()
        const val GREY_STEPS = 10
        const val WARP_SLICES = 32
        const val MAX_ZONES = 4

        fun degrees(radians: Float) = radians * 57.29578f
    }
}
