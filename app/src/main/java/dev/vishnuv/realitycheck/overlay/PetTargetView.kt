package dev.vishnuv.realitycheck.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.util.Log
import com.airbnb.lottie.LottieDrawable
import dev.vishnuv.realitycheck.scene.LifePreset
import dev.vishnuv.realitycheck.scene.StuckBody
import dev.vishnuv.realitycheck.scene.petPose
import dev.vishnuv.realitycheck.scene.stuckArrows
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

// A built-in pet. At rest it shows one pre-rendered pose bitmap, so it costs no more than a still
// image; poses are rendered off the main thread when health changes. Only the death sequence plays
// the Lottie itself, once, after which the composition is dropped again.
@SuppressLint("ViewConstructor")
class PetTargetView(
    context: Context,
    private val renderer: PoseRenderer,
    private val sizePx: Int,
    // Where arrows stick in the dead body, and the arrow drawn there (upright, head at the top)
    private val body: StuckBody?,
    private val arrow: Bitmap,
    puff: Bitmap,
) : MotionTargetView(context, puff) {
    override val life = LifePreset.CREATURE
    override val health: Float get() = (count.toFloat() / limit).coerceIn(0f, 1f)
    override val final: Boolean get() = deathStarted || pose == DEAD
    override val hasAlt = false
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dst = RectF()
    private val tailSrc = Rect()
    private val worker: ExecutorService = Executors.newSingleThreadExecutor()
    private val poses = HashMap<String, Bitmap>()
    private var pose: String? = null
    private var count = 0
    private var limit = 1
    private var incoming = false
    // Death plays only when the pet dies in front of the user, not when it is already dead at start
    private var seenAlive = false
    // Once death starts nothing changes the pet again today
    private var deathStarted = false
    private var dying: LottieDrawable? = null
    private var deathFrame = 0f
    private var deathStart = 0L
    private val deathClock = FrameClock(onFrame = ::stepDeath)
    private var rendering = false

    override fun show(count: Int, limit: Int, animate: Boolean) {
        // A dead pet still shows every new reel as another arrow
        if (count != this.count && pose == DEAD) invalidate()
        this.count = count
        this.limit = limit
        // Raising the limit above today's count revives a dead pet (never mid-death)
        if (deathStarted && dying == null && count < limit) deathStarted = false
        update()
    }

    // Braces (from the shared motion) and, while upright, panics (its own pose)
    override fun incoming(on: Boolean, now: Long) {
        super.incoming(on, now)
        incoming = on
        update()
    }

    override fun hitPoint(count: Int, limit: Int): Pair<Float, Float> = width * 0.5f to height * BODY_Y

    private fun update() {
        if (deathStarted) return
        val next = petPose(count, limit, incoming)
        if (next == DEAD && seenAlive) return die()
        if (next != DEAD) seenAlive = true
        setPose(next)
    }

    private fun setPose(next: String) {
        if (next == pose && poses.containsKey(next)) return
        pose = next
        if (poses.containsKey(next)) invalidate() else renderMissing()
    }

    // The current pose, plus the panic pose while the pet can still panic, so a shot never waits on a render
    private fun wanted(): Set<String> {
        val current = pose ?: return emptySet()
        val upright = current == AFRAID || current in UPRIGHT
        return if (upright) setOf(current, AFRAID) else setOf(current)
    }

    private fun renderMissing() {
        if (rendering) return
        val missing = wanted() - poses.keys
        if (missing.isEmpty()) return
        rendering = true
        worker.execute {
            // A failed render must not take the accessibility service down; the pet keeps its last pose
            val rendered = runCatching { renderer.render(missing, sizePx) }
                .onFailure { Log.e(TAG, "Pose render failed", it) }
                .getOrNull()
            post {
                rendering = false
                if (rendered == null) return@post
                poses.putAll(rendered)
                // Keep only what the pet can show next
                poses.keys.retainAll(wanted())
                invalidate()
                renderMissing()
            }
        }
    }

    private fun die() {
        deathStarted = true
        worker.execute {
            val drawable = runCatching { renderer.load() }.onFailure { Log.e(TAG, "Death failed to load", it) }.getOrNull()
                ?: return@execute
            val dead = drawable.renderMarker(DEAD, sizePx)
            post {
                poses.clear()
                poses[DEAD] = dead
                pose = DEAD
                val span = drawable.composition.getMarker(DEATH) ?: return@post invalidate()
                dying = drawable
                deathFrame = span.startFrame
                deathStart = System.nanoTime() / 1_000_000
                deathClock.start()
            }
        }
    }

    // Steps the death sequence at the composition's frame rate, then settles on the still dead pose
    private fun stepDeath(nowMs: Long): Boolean {
        val drawable = dying ?: return false
        val span = drawable.composition.getMarker(DEATH) ?: return false
        val frame = span.startFrame + (nowMs - deathStart) * drawable.composition.frameRate / 1000f
        if (frame >= span.startFrame + span.durationFrames) {
            dying = null
            invalidate()
            return false
        }
        deathFrame = frame
        invalidate()
        return true
    }

    override fun drawTarget(canvas: Canvas, alt: Boolean) {
        val drawable = dying
        if (drawable != null) {
            drawable.setBounds(0, 0, width, height)
            drawable.frame = deathFrame.toInt()
            drawable.draw(canvas)
        } else {
            poses[pose]?.let {
                dst.set(0f, 0f, width.toFloat(), height.toFloat())
                canvas.drawBitmap(it, null, dst, paint)
            }
            if (pose == DEAD && body != null) drawStuckArrows(canvas, body)
        }
    }

    // Only the tail sticks out: the arrow's lower part, its cut edge on the body point, turned so the
    // buried head points the way the arrow flew
    private fun drawStuckArrows(canvas: Canvas, body: StuckBody) {
        val scale = STUCK_SCALE * width / sizePx
        val tailW = arrow.width * scale
        val tailH = arrow.height * (1 - BURIED) * scale
        tailSrc.set(0, (arrow.height * BURIED).toInt(), arrow.width, arrow.height)
        for (stuck in stuckArrows(body, count)) {
            val x = stuck.x * width
            val y = stuck.y * height
            canvas.save()
            canvas.rotate(stuck.angle + 90f, x, y)
            dst.set(x - tailW / 2, y, x + tailW / 2, y + tailH)
            canvas.drawBitmap(arrow, tailSrc, dst, paint)
            canvas.restore()
        }
    }

    override fun release() {
        deathClock.stop()
        dying = null
        worker.shutdownNow()
    }

    private companion object {
        const val TAG = "PetTarget"
        const val DEAD = "dead"
        const val DEATH = "death"
        const val AFRAID = "afraid"
        val UPRIGHT = setOf("idle_0", "idle_1", "idle_2")
        // Where shots land on the body, as a fraction of the view's height
        const val BODY_Y = 0.72f
        // Stuck arrows are drawn smaller than flying ones, with the front part buried
        const val STUCK_SCALE = 0.45f
        const val BURIED = 0.4f
    }
}
