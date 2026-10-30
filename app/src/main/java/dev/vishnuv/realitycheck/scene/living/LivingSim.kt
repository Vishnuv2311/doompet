package dev.vishnuv.realitycheck.scene.living

import dev.vishnuv.realitycheck.scene.FAST_FRAME_DELAY_MS
import dev.vishnuv.realitycheck.scene.MAX_DECALS
import dev.vishnuv.realitycheck.scene.REACT_FRAME_DELAY_MS
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

// A living scene as it plays: the victim's look and pose, its marks and what stays, effects, the finale.
// Ported from the lab's newSim, addHit, stepNew, poseNew, emit, burstAt and startFinal; the views only
// draw what this exposes. Positions are screen pixels. `now` is the overlay's clock; inside, time stops
// for each hit stop, like the lab's game time.

// The widget square (boxX, boxY, widgetPx) on a screen; density turns the dp sizes into pixels
class Geometry(val screenW: Float, val screenH: Float, val boxX: Float, val boxY: Float, val widgetPx: Float, val density: Float)

// Which of the optional images the scene has; staysArtHeight: the stays art's visible height, of its square.
// A scene missing thrower or stays art plays without them.
class LivingInfo(
    val hasWoken: Boolean,
    val hasHurt: Boolean,
    val hasFinal: Boolean,
    val staysArtHeight: Float,
    val hasThrower: Boolean = true,
    val hasStays: Boolean = true,
    // Where the stays art's visible box is centred, below (+) or above (-) its square's centre, of its square
    val staysArtOffsetY: Float = 0f,
)

// The target window around the widget, in screen px (whole pixels): room for bursts sprayed back toward
// the thrower (about 1.8 widths right), the Zzz and smoke rising, and a finale flag at the lowest point a
// recipe may use (1.4 widths down)
class Window(val left: Float, val top: Float, val right: Float, val bottom: Float)

fun targetWindow(geo: Geometry): Window = Window(
    (geo.boxX - 0.5f * geo.widgetPx).coerceAtLeast(0f).toInt().toFloat(),
    (geo.boxY - 0.7f * geo.widgetPx).coerceAtLeast(0f).toInt().toFloat(),
    (geo.boxX + 2f * geo.widgetPx).toInt().toFloat(),
    (geo.boxY + 1.6f * geo.widgetPx).toInt().toFloat(),
)

enum class Look { VICTIM, WOKEN, HURT, FINAL }

// The pose as parts, for tests and the view's warp; the view draws with LivingSim.matrix. dx, dy and the
// shake are px, rotations degrees. rotation turns about the body's centre; scale and baseRotation about its
// ground point; the dead move about the ground point again, after the finale's turn.
class BodyPose {
    var scaleX = 1f; var scaleY = 1f; var rotation = 0f; var baseRotation = 0f
    var dx = 0f; var dy = 0f; var shakeX = 0f; var shakeY = 0f; var shakeRot = 0f
    var deadRotation = 0f; var deadScaleX = 1f; var deadScaleY = 1f; var deadDx = 0f; var deadDy = 0f
    var warp = 0f
    var warpAt: Pt? = null
}

// One thrown thing as drawn now (screen px, degrees). bolt > 0: lightning from (fromX, fromY) to (toX, toY)
// at that alpha, its jitter from seed.
class ShotView {
    var visible = false
    var x = 0f; var y = 0f; var rotation = 0f; var alpha = 1f; var sizePx = 0f; var flip = false
    var bolt = 0f; var fromX = 0f; var fromY = 0f; var toX = 0f; var toY = 0f; var seed = 0
}

class LivingSim(
    private val recipe: Recipe,
    private val body: BodyShape,
    private val info: LivingInfo,
    private val geo: Geometry,
    private val seed: Int,
) {
    var alwaysOn = false

    val pose = BodyPose()
    // Body fractions of the widget square to screen px, as drawn now
    val matrix = Affine()
    val particles = Particles()

    var idleUntil = NEVER
        private set
    // Eased damage (0..1), the idle amplitude and the hurt weight of the last step, for the view's glow and dizzy stars
    var damage = 0f
        private set
    var amplitude = 0f
        private set
    var hurtWeight = 0f
        private set
    // Game time of the last step
    var gameTime = 0L
        private set

    private val W = geo.widgetPx
    private val random = Random(seed)
    private val wake = Wake(recipe.sleep, recipe.hurt.from)
    private val aspect = endAspect(body, recipe.perReel)

    private var count = 0
    private var limit = 1
    // NEVER before the first step (a Long, not Long?: no boxing per frame)
    private var lastNow = NEVER
    private var paused = 0L
    private var frameNo = 0
    private var phase = 0f

    private var trauma = 0f
    private var flashT0 = NEVER
    private var springT0 = NEVER
    private var pumpT0 = NEVER
    private var hitStopFrom = NEVER
    private var hitStopUntil = NEVER
    private var brace = 0f
    private var braceSide = 1f
    private var lastSide = 1
    private var bracing = false

    private var finalActive = false
    private var finalT0 = NEVER
    private var finalSwapped = false
    private var finalDone = false
    private var swapAt = NEVER
    private var stopped = false

    private val marks = arrayOfNulls<Mark>(MAX_DECALS)
    private val markBorn = LongArray(MAX_DECALS) { NEVER }
    private val residues = arrayOfNulls<Residue>(MAX_DECALS)
    private val residueBorn = LongArray(MAX_DECALS) { NEVER }
    private val residueAnim = IntArray(MAX_DECALS)

    private val emitted = FloatArray(EMITTERS)
    private var cough = -1L
    private var steamSide = 1f
    private var delay = 0L

    // Shots: pooled, at most MAX_IN_FLIGHT in the air at once (more reels count at once)
    private val pool = Array(MAX_IN_FLIGHT) { Shot() }
    val shots: Array<ShotView> = Array(MAX_IN_FLIGHT) { ShotView() }
    // Reused each frame: moves, flight points and the thrower's pose
    private val motion = Motion()
    private val deadMotion = Motion()
    private val finale = FinalePose()
    private val flyA = XY()
    private val flyB = XY()
    private val thrower = ThrowerPose()
    private var throwerShown = false
    var throwerRun: ThrowerRun? = null
        private set
    // The edge the current volley comes from; null between volleys
    var volleyEdge: Edge? = null
        private set
    private val crosses = crossesScreen(recipe.thrown.arrives)
    private val outcome = outcomeOf(recipe)
    private val throwerSpec = recipe.thrower?.takeIf { it.action != ThrowAction.NONE && info.hasThrower }
    // With no stays art (and nothing thrown that stays itself) nothing is left behind
    private val staysMode = if (!info.hasStays && !recipe.thrown.staysIsThrown) StaysMode.NONE else recipe.stays.mode
    // Motion off since the last animated hit: no idle loop, always-on or startle until motion is back
    private var resting = false
    private val throwerPx = throwerSizeDp(W / geo.density) * geo.density
    private val residueFromX = FloatArray(MAX_DECALS)
    private val residueFromY = FloatArray(MAX_DECALS)
    private val residueFromRot = FloatArray(MAX_DECALS)

    // Scratch for bodyPoint and bodyTop
    private var ox = 0f
    private var oy = 0f

    val look: Look
        get() = when {
            finalSwapped && info.hasFinal -> Look.FINAL
            info.hasHurt && damageFraction(count, limit) >= recipe.hurt.from -> Look.HURT
            info.hasWoken && recipe.sleep.start == Start.ASLEEP && wake.level > 0.5f -> Look.WOKEN
            else -> Look.VICTIM
        }

    val final: Boolean get() = finalActive
    val finaleProgress: Float get() = if (!finalActive) 0f else ((gameTime - finalT0) / finaleMs(recipe.finale.transition).toFloat()).coerceIn(0f, 1f)
    // A made final image shows its own damage
    val marksHidden: Boolean get() = finalSwapped && info.hasFinal
    var flash = 0f
        private set
    // How long ago the final image took over (very long for a victim already dead at start)
    val sinceSwapMs: Long get() = if (swapAt == NEVER) Long.MAX_VALUE / 4 else gameTime - swapAt
    // Frame number, for flickers
    val frame: Int get() = frameNo

    val markCount: Int get() = if (recipe.damage.kind == DamageKind.NONE) 0 else markCount(count, limit)
    fun mark(i: Int): Mark = marks[i] ?: markAt(seed, i, recipe.damage, body).also { marks[i] = it }
    fun markScale(i: Int, now: Long): Float {
        val born = markBorn[i]
        if (born == NEVER) return 1f
        return lerp(0.3f, 1f, easeOutBack(((now - paused - born) / MARK_GROW_MS).coerceIn(0f, 1f)))
    }

    // False while marks or stuck things grow in or the flash shows: the view can reuse the body it drew last
    // otherwise (the look, counts and tint are its own to compare)
    fun bodySettled(now: Long): Boolean {
        val g = now - paused
        if (flash > 0.01f) return false
        for (i in 0 until MAX_DECALS) {
            if (markBorn[i] != NEVER && g - markBorn[i] < MARK_GROW_MS) return false
            if (residueBorn[i] != NEVER && g - residueBorn[i] < 800) return false
        }
        return true
    }

    val residueCount: Int get() = if (staysMode == StaysMode.NONE) 0 else minOf(count, recipe.stays.cap)
    fun residue(i: Int): Residue =
        residues[i] ?: residueAt(seed, i, recipe.stays, info.staysArtHeight, recipe.damage, body).also { residues[i] = it }
    fun residueScale(i: Int, now: Long): Float {
        val te = now - paused - residueBorn[i]
        return when (residueAnim[i]) {
            ANIM_POP -> lerp(1.7f, 1f, easeOutBack((te / 200f).coerceIn(0f, 1f)))
            ANIM_SETTLE -> lerp(1.12f, 1f, (te / 160f).coerceIn(0f, 1f))
            else -> 1f
        }
    }

    // Where a thing that stays is now, in fractions of the widget square (body fractions when onBody): its
    // resting place, unless it is still falling into the pile or drifting down from where the shot landed
    fun residueX(i: Int, now: Long): Float = residueFly(i, now, 0)
    // Stacked things sit on each other by the art's visible box, not its square (the lab's off)
    fun residueY(i: Int, now: Long): Float {
        val y = residueFly(i, now, 1)
        val mode = residue(i).mode
        return if (mode == StaysMode.STACK_TOP || mode == StaysMode.STACK_SIDE) y - info.staysArtOffsetY * residue(i).size else y
    }
    fun residueRot(i: Int, now: Long): Float = residueFly(i, now, 2)

    private fun residueFly(i: Int, now: Long, part: Int): Float {
        val res = residue(i)
        val rest = when (part) { 0 -> res.x; 1 -> res.y; else -> res.rot }
        if (residueAnim[i] != ANIM_FROM) return rest
        val pile = res.mode == StaysMode.PILE
        val q = ((now - paused - residueBorn[i]) / if (pile) 340f else 760f).coerceIn(0f, 1f)
        if (q >= 1f) return rest
        return when (part) {
            0 -> lerp(residueFromX[i], res.x, q) + if (pile) 0f else sin(q * 9) * 0.08f * (1 - q)
            1 -> lerp(residueFromY[i], res.y, if (pile) easeIn(q) else easeInOut(q))
            else -> if (pile) lerp(residueFromRot[i], res.rot, q) else res.rot + sin(q * 7) * 0.6f
        }
    }

    // Today's state when the scene appears; already at the limit it shows its end at once
    fun start(count: Int, limit: Int, now: Long) {
        this.count = count.coerceAtLeast(0)
        this.limit = limit.coerceAtLeast(1)
        lastNow = NEVER
        paused = 0
        stopped = false
        resting = false
        gameTime = now
        trauma = 0f; flashT0 = NEVER; springT0 = NEVER; pumpT0 = NEVER; hitStopFrom = NEVER; hitStopUntil = NEVER
        brace = 0f; flash = 0f; cough = -1; emitted.fill(0f)
        for (sh in pool) sh.active = false
        throwerRun = null; volleyEdge = null; bracing = false
        particles.clear()
        wake.start(this.count, this.limit)
        damage = damageFraction(this.count, this.limit)
        markBorn.fill(NEVER); residueBorn.fill(NEVER); residueAnim.fill(ANIM_NONE)
        finalActive = false; finalSwapped = false; finalDone = false
        if (atLimit(this.count, this.limit)) startFinal(now, instant = true)
        // Like the lab on a restart: a short look at it moving, then still
        idleUntil = now + START_IDLE_MS
        amplitude = idle(now)
        pose(now)
        delay = delayFor(now, now)
        updateShots(now)
    }

    // A hit that lands right now: count is today's count including it
    fun hitNow(count: Int, limit: Int, now: Long) = land(count, limit, now - paused, null, quiet = false)

    // A counted reel. Animated, it is thrown from the volley's screen edge (by the thrower, when the scene has
    // one) and counts when it lands; with motion off, or with MAX_IN_FLIGHT shots already in the air, it
    // counts at once
    fun hit(count: Int, limit: Int, now: Long, animate: Boolean) {
        val g = now - paused
        if (count < this.count) {
            // A new day (the count went back): today's state, as when the scene appears
            start(count, limit, now)
            if (!animate) rest(now)
            return
        }
        val pending = count - this.count - inAir()
        if (!animate) {
            if (pending > 0) land(this.count + pending, limit, g, null, quiet = true)
            rest(now)
            return
        }
        resting = false
        if (pending <= 0) return
        this.limit = limit.coerceAtLeast(1)
        idleUntil = g + IDLE_WINDOW_MS
        val free = pool.firstOrNull { !it.active }
        if (free == null) {
            land(this.count + pending, limit, g, null, quiet = false)
            trauma = minOf(1f, trauma + 0.2f)
            return
        }
        if (pending > 1) land(this.count + pending - 1, limit, g, null, quiet = false)
        launch(free, g)
    }

    // The overlay is going away: nothing in the air, nothing moving, the clock can stop
    fun stop() {
        stopped = true
        for (sh in pool) sh.active = false
        for (v in shots) v.visible = false
        throwerRun = null
        volleyEdge = null
        particles.clear()
        idleUntil = NEVER
        delay = 0
    }

    fun frameDelayMs(@Suppress("UNUSED_PARAMETER") now: Long): Long = delay

    fun volleyActive(now: Long): Boolean = pool.any { it.active } || throwerRun?.showing(now - paused) == true

    // Null when the scene has no thrower or none is showing. The same object each frame: read it, don't keep it.
    fun throwerPose(now: Long): ThrowerPose? {
        updateThrower(now)
        return if (throwerShown) thrower else null
    }

    private fun updateThrower(now: Long) {
        val run = throwerRun
        val spec = throwerSpec
        val g = now - paused
        throwerShown = run != null && spec != null && run.showing(g)
        if (throwerShown) throwerPose(run!!, spec!!, g, throwerPx, W, geo.boxX + W / 2, geo.boxY + W / 2, thrower)
    }

    private fun idle(g: Long): Float = if (resting) 0f else idleAmplitude(g, idleUntil, alwaysOn)

    private fun inAir(): Int = pool.count { it.active && it.flying }

    // Advances to now; false when nothing moves any more and the clock can stop
    fun step(now: Long): Boolean {
        if (stopped) return false
        val last = lastNow
        var dt = 0L
        if (last != NEVER) {
            val stop = (minOf(now, hitStopUntil) - maxOf(last, hitStopFrom)).coerceAtLeast(0)
            paused += stop
            dt = (now - last - stop).coerceIn(0, MAX_DT_MS)
        }
        lastNow = now
        val g = now - paused
        gameTime = g
        frameNo++

        bracing = false
        for (sh in pool) {
            if (!sh.active) continue
            if (sh.flying) {
                if (g - sh.t0 >= sh.dur) landShot(sh, now, g) else if (g >= sh.t0) bracing = true
            }
            if (!sh.flying && g - sh.afterT0 > AFTER_MS.getValue(sh.outcome)) sh.active = false
        }

        // Only a victim that is awake sees it coming
        val target = if (wake.braces(bracing, recipe.impact.afraid)) 1f else 0f
        brace = stepTo(brace, target, dt / if (target > brace) 140f else 220f)
        trauma = (trauma - dt * 0.0019f).coerceAtLeast(0f)
        damage = toward(damage, damageFraction(count, limit), dt, DAMAGE_TAU_MS)
        phase += dt * recipe.idle.speed * (1 - 0.4f * damage) / 1000
        wake.step(g, dt, count, limit, finalActive)
        if (finalActive && !finalDone) {
            val p = finaleProgress
            if (!finalSwapped && p >= FINALE_SWAP_AT) { finalSwapped = true; swapAt = g; finalBurst() }
            if (p >= 1f) finalDone = true
        }
        flash = when {
            flashT0 == NEVER -> 0f
            now < hitStopUntil -> FLASH
            else -> FLASH * (1 - (g - flashT0) / FLASH_MS).coerceIn(0f, 1f)
        }
        particles.step(dt)
        amplitude = idle(g)
        if (amplitude > 0) emit(dt, g)
        pose(g)
        if (!volleyActive(now)) volleyEdge = null
        delay = delayFor(now, g)
        updateShots(now)
        return delay > 0
    }

    // Motion went off: the idle loop and always-on stop until the next animated hit or start; shots already in
    // the air still land. The new state is ready to draw once.
    private fun rest(now: Long) {
        val g = now - paused
        resting = true
        idleUntil = minOf(idleUntil, g)
        refresh(now, g)
    }

    private fun refresh(now: Long, g: Long) {
        amplitude = idle(g)
        pose(g)
        delay = delayFor(now, g)
        updateShots(now)
    }

    // ---------- hits ----------

    // shot: the shot that landed, if any. quiet (motion off): the new state only, no reaction or effects.
    private fun land(count: Int, limit: Int, g: Long, shot: Shot?, quiet: Boolean) {
        val before = this.count
        if (count < before || (finalActive && !atLimit(count, limit))) {
            // A new day or a raised limit: start over from today's state
            start(count, limit, g + paused)
            return
        }
        this.count = count
        this.limit = limit.coerceAtLeast(1)
        // With motion off a sleeper that would doze off again sleeps on: nothing would ever show it nodding off
        val sleepsOn = quiet && wake.canDoze(count, this.limit)
        if (!sleepsOn && wake.onHit(g)) { particles.clear(Sprite.Z); if (!quiet) exclaim() }
        if (quiet) {
            damage = damageFraction(count, this.limit)
        } else {
            pumpT0 = g
            idleUntil = g + IDLE_WINDOW_MS
        }

        val marksBefore = if (recipe.damage.kind == DamageKind.NONE) 0 else markCount(before, this.limit)
        for (i in marksBefore until markCount) markBorn[i] = if (quiet) NEVER else g

        val from = recipe.hurt.from
        if (!quiet && before.toFloat() / this.limit < from && damageFraction(count, this.limit) >= from && !atLimit(count, this.limit)) {
            trauma = minOf(1f, trauma + 0.35f)
            bodyTop()
            burstAt(HURT_BURST[recipe.hurt.effect] ?: Burst.STARS, ox, oy, 6, 1.2f)
        }

        if (staysMode != StaysMode.NONE) {
            for (i in minOf(before, recipe.stays.cap) until residueCount) {
                residueBorn[i] = if (quiet) NEVER else g
                residueAnim[i] = residueAnimFor(i, shot, quiet)
            }
        }
        if (atLimit(count, this.limit) && !finalActive) startFinal(g, instant = quiet)
    }

    // Ground things fall in from where the shot landed (or the thrown thing itself drops into the pile);
    // a thing that vanished into its stuck copy settles; the rest pop in
    private fun residueAnimFor(i: Int, shot: Shot?, quiet: Boolean): Int {
        if (quiet) return ANIM_NONE
        val mode = staysMode
        if (mode == StaysMode.PILE || mode == StaysMode.SCATTER) {
            if (shot == null || (mode == StaysMode.PILE && shot.outcome != Outcome.TO_RESIDUE)) return ANIM_POP
            residueFromX[i] = (shot.toX - geo.boxX) / W
            residueFromY[i] = (shot.toY - geo.boxY) / W
            residueFromRot[i] = 0f
            return ANIM_FROM
        }
        return if (shot != null && shot.outcome == Outcome.VANISH) ANIM_SETTLE else ANIM_POP
    }

    private fun startFinal(g: Long, instant: Boolean) {
        finalActive = true
        finalT0 = if (instant) NEVER else g + FINALE_DELAY_MS
        finalSwapped = instant
        finalDone = instant
        swapAt = NEVER
    }

    private fun finalBurst() {
        when (recipe.finale.transition) {
            Ending.COLLAPSE -> { bodyPoint(0.5f, 0.55f); burstAt(Burst.DUST, ox, oy, 9, 1.4f); trauma = minOf(1f, trauma + 0.7f) }
            Ending.POP -> {
                bodyPoint(0.5f, 0.55f)
                val x = ox; val y = oy
                burstAt(Burst.SPARKS, x, y, 10, 2f); burstAt(Burst.DUST, x, y, 6, 1.2f)
                particles.spawn(Sprite.SKULL, x, y - W * 0.3f, 0f, -W * 0.12f, 0f, 1300, W * 0.22f, W * 0.34f, alpha0 = 0.95f)
                trauma = 1f
            }
            Ending.FLIP -> { bodyPoint(0.5f, 0.55f); burstAt(Burst.STARS, ox, oy, 5, 1.2f) }
            Ending.TIP_OVER, Ending.SLUMP -> { bodyPoint(0.5f, 0.9f); burstAt(Burst.DUST, ox, oy, 6, 1f); trauma = minOf(1f, trauma + 0.4f) }
            Ending.BURY -> trauma = minOf(1f, trauma + 0.3f)
            Ending.FLATTEN -> Unit
        }
    }

    // ---------- shots ----------

    private class Shot {
        var active = false
        var flying = false
        var fromX = 0f; var fromY = 0f; var toX = 0f; var toY = 0f; var lift = 0f
        var t0 = 0L; var dur = 1L; var afterT0 = 0L
        var size = 0f; var held = false; var spin = false; var along = false; var tip = 0f; var flip = false
        var outcome = Outcome.BOUNCE
        var index = 0
        var bvx = 0f; var bvy = 0f; var bg = 0f; var ux = 1f
    }

    private fun launch(sh: Shot, g: Long) {
        val r = recipe
        val arrives = r.thrown.arrives
        val inFlight = inAir()
        val index = count + inFlight
        val rnd = Random(seed * 7919 + index * 31 + 13)
        target(index, rnd)
        val tx = ox
        val ty = oy
        // Small while it crosses the reel; near the widget it keeps its own size
        val size = if (crosses) flightSizeDp(W / geo.density) * geo.density else r.thrown.size * W
        val sp = SPAWN_DP * geo.density

        // A thrower still on screen, even sliding out, takes the next throw (it comes back instead of vanishing)
        val run = throwerRun?.takeIf { throwerSpec != null && it.showing(g) }
        val edge = when {
            run != null -> run.edge
            crosses -> volleyEdge?.takeIf { pool.any { it.active } }
                ?: chooseEdge(arrives, tx, ty, geo.screenW, geo.screenH, W, if (throwerSpec != null) -throwerPx * 0.45f else size, rnd)
            throwerSpec != null && (throwerSpec.action == ThrowAction.DROP || arrives == Arrives.DROP) ->
                Edge(geo.boxX + W * 0.55f, geo.boxY - sp - throwerPx * 0.2f, 0f, 1f)
            throwerSpec != null -> Edge(geo.boxX + W + sp + throwerPx * 0.1f, geo.boxY + W * if (arrives == Arrives.SHOOT) 0.18f else 0.3f, -1f, 0f)
            else -> {
                // Beside the widget, as in the lab's launch
                val right = geo.boxX + W + sp + size / 2
                when (arrives) {
                    Arrives.SLIDE_IN -> Edge(right, ty, -1f, 0f)
                    Arrives.PUNCH_IN -> Edge(right + size * 0.2f, ty, -1f, 0f)
                    else -> Edge(geo.boxX + W + sp * 0.6f, geo.boxY - sp, -1f, 0f)
                }
            }
        }
        volleyEdge = edge
        val t0 = if (throwerSpec != null) {
            val thrower = run ?: ThrowerRun(edge, g).also { throwerRun = it }
            thrower.queue(g)
        } else {
            g + inFlight * 110L
        }
        val dist = hypot(tx - edge.x, ty - edge.y)
        val away = if (edge.x >= tx) 1f else -1f
        sh.active = true; sh.flying = true
        sh.fromX = edge.x; sh.fromY = edge.y; sh.toX = tx; sh.toY = ty
        sh.lift = if (crosses) arcLift(dist, W) else W * 0.7f
        sh.t0 = t0; sh.dur = flightMs(arrives, dist, geo.screenW, crosses)
        sh.size = size; sh.held = throwerSpec != null
        sh.spin = r.thrown.spin && arrives == Arrives.THROW_ARC
        sh.along = r.thrown.pointFirst || arrives == Arrives.SHOOT
        sh.tip = TIP_ANGLE.getValue(r.thrown.tip)
        sh.flip = arrives == Arrives.FLY_IN && tx > edge.x
        sh.outcome = outcome; sh.index = index
        sh.bvx = away * W * 0.45f * (0.7f + rnd.nextFloat() * 0.6f); sh.bvy = -W * 0.9f; sh.bg = W * 5f; sh.ux = away
        braceSide = away
    }

    // Where shot `index` lands, into (ox, oy): the recipe's target, else the mark or the thing that stays it
    // makes, else anywhere on the body
    private fun target(index: Int, rnd: Random) {
        val r = recipe
        val t = r.thrown.target
        val b = body.bounds
        when {
            t != null -> bodyPoint(t.x, t.y)
            r.damage.kind != DamageKind.NONE -> {
                val m = mark((markCount(index + 1, limit) - 1).coerceIn(0, MAX_DECALS - 1))
                bodyPoint(m.x, m.y)
            }
            staysMode != StaysMode.NONE && index < r.stays.cap -> {
                val res = residue(index)
                when (res.mode) {
                    StaysMode.STACK_SIDE -> { ox = geo.boxX + res.x * W; oy = geo.boxY + res.y * W }
                    StaysMode.PILE -> bodyPoint((b.left + b.right) / 2 + (rnd.nextFloat() - 0.5f) * 0.1f, b.top + 0.06f)
                    StaysMode.SCATTER -> stickPoint(rnd, body).let { bodyPoint(it.x, it.y) }
                    else -> bodyPoint(res.x, res.y)
                }
            }
            else -> stickPoint(rnd, body).let { bodyPoint(it.x, it.y) }
        }
    }

    private fun landShot(sh: Shot, now: Long, g: Long) {
        val imp = recipe.impact
        sh.flying = false
        sh.afterT0 = g
        if (imp.hitStop) { hitStopFrom = now; hitStopUntil = now + HIT_STOP_MS }
        flashT0 = if (imp.flash) g else NEVER
        if (imp.squash) springT0 = g
        if (imp.shake) trauma = minOf(1f, trauma + 0.45f)
        lastSide = if (sh.fromX >= sh.toX) 1 else -1
        if (sh.outcome != Outcome.SWALLOW) {
            burstAt(imp.burst, sh.toX, sh.toY, if (imp.burst == Burst.FEATHERS) 3 else 5, 1f, sh.fromX, sh.fromY)
        }
        land(count + 1, limit, g, sh, quiet = false)
    }

    private fun updateShots(now: Long) {
        val g = now - paused
        val hand = if (throwerSpec != null) throwerPose(now) else null
        for (k in pool.indices) {
            val sh = pool[k]
            val v = shots[k]
            v.visible = false
            v.bolt = 0f
            if (!sh.active) continue
            v.sizePx = sh.size; v.flip = sh.flip; v.alpha = 1f
            v.fromX = sh.fromX; v.fromY = sh.fromY; v.toX = sh.toX; v.toY = sh.toY; v.seed = sh.index
            if (sh.flying) {
                if (g < sh.t0) {
                    // In the thrower's hand while it winds up
                    if (!sh.held || hand == null || !heldUntilRelease(sh.t0, g)) continue
                    v.x = sh.fromX + (hand.x - sh.fromX) * 0.15f; v.y = sh.fromY
                    v.rotation = if (sh.along) degrees(flyAngle(sh, 0f) - sh.tip) else 0f
                    v.flip = false
                    v.visible = true
                    continue
                }
                val p = ((g - sh.t0) / sh.dur.toFloat()).coerceIn(0f, 1f)
                if (sh.outcome == Outcome.FLASH) {
                    // Lightning gathers at its start, then strikes on landing
                    v.x = sh.fromX; v.y = sh.fromY; v.sizePx = sh.size * (0.6f + 0.4f * p); v.alpha = p; v.rotation = 0f
                    v.visible = true
                    continue
                }
                flightPos(recipe.thrown.arrives, sh.fromX, sh.fromY, sh.toX, sh.toY, sh.lift, W, p, flyA)
                v.x = flyA.x; v.y = flyA.y
                v.rotation = when {
                    sh.spin -> degrees(-3 * PI.toFloat() * p)
                    sh.along -> degrees(flyAngle(sh, p) - sh.tip)
                    else -> 0f
                }
                v.alpha = if (sh.held) 1f else (p / 0.3f).coerceIn(0f, 1f)
                v.visible = true
                continue
            }
            val te = (g - sh.afterT0).toFloat()
            when (sh.outcome) {
                Outcome.BOUNCE -> {
                    val ts = te / 1000
                    v.x = sh.toX + sh.bvx * ts; v.y = sh.toY + sh.bvy * ts + 0.5f * sh.bg * ts * ts
                    v.rotation = degrees((if (sh.spin) -3 * PI.toFloat() else 0f) - te * 0.012f)
                    v.alpha = (1 - te / 320).coerceIn(0f, 1f)
                }
                Outcome.FLY_OFF -> {
                    val q = (te / 320).coerceIn(0f, 1f)
                    v.x = sh.toX + sh.ux * W * 0.9f * q; v.y = sh.toY - W * 0.5f * q; v.rotation = 0f; v.alpha = 1 - q
                    v.flip = if (sh.ux < 0) !sh.flip else sh.flip
                }
                Outcome.RETRACT -> {
                    val q = (te / 170).coerceIn(0f, 1f)
                    v.x = lerp(sh.toX, sh.fromX, easeIn(q)); v.y = lerp(sh.toY, sh.fromY, easeIn(q)); v.rotation = 0f; v.alpha = 1 - q * 0.3f
                }
                Outcome.SWALLOW -> {
                    val q = (te / 110).coerceIn(0f, 1f)
                    v.x = sh.toX; v.y = sh.toY; v.rotation = 0f; v.alpha = 1 - q; v.sizePx = sh.size * (1 - q); v.flip = false
                }
                Outcome.FLASH -> {
                    val a = (1 - te / 130).coerceIn(0f, 1f)
                    v.x = sh.fromX; v.y = sh.fromY; v.rotation = 0f; v.alpha = a; v.bolt = a
                }
                Outcome.VANISH, Outcome.TO_RESIDUE -> continue
            }
            v.visible = true
        }
    }

    private fun flyAngle(sh: Shot, p: Float): Float {
        val a = flightPos(recipe.thrown.arrives, sh.fromX, sh.fromY, sh.toX, sh.toY, sh.lift, W, maxOf(0f, p - 0.02f), flyA)
        val c = flightPos(recipe.thrown.arrives, sh.fromX, sh.fromY, sh.toX, sh.toY, sh.lift, W, minOf(1f, p + 0.02f), flyB)
        return atan2(c.y - a.y, c.x - a.x)
    }

    // ---------- pose ----------

    private fun pose(g: Long) {
        val r = recipe
        val bb = body.bounds
        val px = geo.boxX + W * (bb.left + bb.right) / 2
        val py = geo.boxY + W * bb.bottom
        val cy = geo.boxY + W * (bb.top + bb.bottom) / 2
        var sx = 1f; var sy = 1f; var rot = 0f; var dx = 0f; var dy = 0f; var warp = 0f

        rot += -braceSide * 6 * brace; sx *= 1 + 0.03f * brace; sy *= 1 - 0.06f * brace
        if (r.impact.squash) {
            val te = g - springT0
            if (te in 0 until 700) { val x = -exp(-te / 120f) * cos(te * 0.022f); sy *= 1 + 0.24f * x; sx *= 1 - 0.14f * x }
        }
        hurtWeight = hurtWeight(damage, r.hurt.from)
        val h = hurtWeight
        if (!finalActive && amplitude > 0) {
            // Alive moves give way to the hurt move; with no hurt move they only slow down
            val hurtOn = r.hurt.move != HurtMove.NONE
            val e = amplitude * (if (hurtOn) 1 - h else 1 - 0.6f * h) * shock(g - wake.hitAt, damage)
            val m = idleMove(if (wake.level < 0.5f) IdleMove.BREATHE else r.idle.move, phase, e, frameNo, motion)
            sx *= m.scaleX; sy *= m.scaleY; rot += m.rotation; dx += m.dx * W; dy += m.dy * W
            if (hurtOn && h > 0) {
                val k = hurtMove(r.hurt.move, g / 1000f, amplitude * h, frameNo, motion)
                sx *= k.scaleX; sy *= k.scaleY; rot += k.rotation; dx += k.dx * W; dy += k.dy * W
            }
        }
        // Jolted awake: it jumps, then looks around for whoever did it
        val tw = g - wake.wokeAt
        if (!resting) {
            val st = startle(tw, motion)
            dy += st.dy * W; sy *= st.scaleY
            if (!finalActive) { val lk = lookAround(tw, motion); dx += lk.dx * W; rot += lk.rotation }
        }

        // A made final image already shows how the body ended up, so the day's change stops at the swap
        val madeFinal = finalSwapped && info.hasFinal
        val d = if (madeFinal) 0f else damage
        val a = r.perReel.amount
        when (if (madeFinal) BodyChange.NONE else r.perReel.body) {
            BodyChange.SINK -> { sy *= 1 - 0.45f * a * d; sx *= 1 + 0.08f * a * d }
            BodyChange.INFLATE -> {
                val te = g - pumpT0
                warp = a * d + if (te in 0 until 600) 0.12f * exp(-te / 150f) else 0f
                sy *= 1 + 0.08f * a * d
            }
            BodyChange.SHRINK -> { sx *= 1 - a * d; sy *= 1 - a * d }
            BodyChange.TILT -> rot += -40 * a * d
            BodyChange.NONE -> Unit
        }
        var finalRot = 0f
        if (finalActive) {
            val fp = finalePose(r.finale.transition, finaleProgress, info.hasFinal, aspect, lastSide, bb, finale)
            sx *= fp.scaleX; sy *= fp.scaleY; dy += fp.dy * W; rot += fp.baseRotation; finalRot = fp.rotation
        }
        val dead = if (finalDone && amplitude > 0) deadMove(r.dead, g / 1000f, amplitude, deadMotion) else null
        val s = trauma * trauma
        val t = g / 1000f
        val shx = 0.07f * W * s * noise(t, 1)
        val shy = 0.05f * W * s * noise(t, 2)
        val shr = 5 * s * noise(t, 3)

        matrix.reset()
        matrix.translate(shx + dx, shy + dy)
        if (dead != null) {
            matrix.translate(dead.dx * W, dead.dy * W)
            matrix.translate(px, py); matrix.rotate(dead.rotation); matrix.scale(dead.scaleX, dead.scaleY); matrix.translate(-px, -py)
        }
        matrix.translate(px, cy); matrix.rotate(finalRot + shr); matrix.translate(-px, -cy)
        matrix.translate(px, py); matrix.rotate(rot); matrix.scale(sx, sy); matrix.translate(-px, -py)

        pose.scaleX = sx; pose.scaleY = sy; pose.rotation = finalRot; pose.baseRotation = rot
        pose.dx = dx; pose.dy = dy; pose.shakeX = shx; pose.shakeY = shy; pose.shakeRot = shr
        pose.deadRotation = dead?.rotation ?: 0f; pose.deadScaleX = dead?.scaleX ?: 1f; pose.deadScaleY = dead?.scaleY ?: 1f
        pose.deadDx = (dead?.dx ?: 0f) * W; pose.deadDy = (dead?.dy ?: 0f) * W
        pose.warp = warp; pose.warpAt = r.perReel.at
    }

    // A point of the victim's square (fractions), as drawn now, into (ox, oy)
    private fun bodyPoint(x: Float, y: Float, dyW: Float = 0f) {
        val sx = geo.boxX + x * W
        val sy = geo.boxY + (y + dyW) * W
        ox = matrix.mapX(sx, sy); oy = matrix.mapY(sx, sy)
    }

    // The top centre of the victim as drawn now, whichever way up it is, into (ox, oy)
    private fun bodyTop() {
        val b = body.bounds
        var sumX = 0f
        var minY = Float.MAX_VALUE
        for (k in 0 until 4) {
            bodyPoint(if (k % 2 == 0) b.left else b.right, if (k < 2) b.top else b.bottom)
            sumX += ox; minY = minOf(minY, oy)
        }
        ox = sumX / 4; oy = minY
    }

    // ---------- effects ----------

    private inline fun every(key: Int, interval: Float, dt: Long, fire: () -> Unit) {
        emitted[key] += dt
        var n = 0
        while (emitted[key] >= interval && n < 3) { emitted[key] -= interval; fire(); n++ }
        if (emitted[key] > interval) emitted[key] = 0f
    }

    private fun emit(dt: Long, g: Long) {
        val r = recipe
        val d = damageFraction(count, limit)
        if (!finalActive) {
            if (wake.showsZzz()) every(E_ZZZ, ZZZ_EVERY_MS.toFloat(), dt) {
                val at = r.sleep.zzzFrom ?: DEFAULT_ZZZ
                bodyPoint(at.x, at.y)
                particles.spawn(
                    Sprite.Z, ox, oy, W * 0.12f, -W * 0.16f, 0f, 2000, W * 0.13f, W * 0.27f,
                    rot = -14f, alpha0 = 0.95f, sway = W * 0.04f, phase = random.nextFloat() * 6, fadeIn = true,
                )
            }
            val at = r.idle.at ?: DEFAULT_AT
            when (r.idle.effect) {
                Effect.EXHAUST -> every(E_EXHAUST, 700f, dt) { smoke(Sprite.SMOKE_LIGHT, at.x, at.y, if (at.x < 0.5f) -0.3f else 0.3f, -0.06f, 1300, 0.1f, 0.3f, 0.7f, 0.04f) }
                Effect.WISP -> every(E_WISP, 900f, dt) { smoke(Sprite.SMOKE_GREY, at.x, at.y, 0.04f, -0.32f, 1500, 0.06f, 0.22f, 0.6f, 0.08f) }
                Effect.SWEAT -> if (d > 0.15f) every(E_SWEAT, lerp(1500f, 450f, d), dt) {
                    bodyPoint(at.x, at.y)
                    drop(Sprite.TEAR, ox + (random.nextFloat() - 0.5f) * W * 0.1f, oy, -0.1f, 0.12f, 700)
                }
                else -> Unit
            }
            val smokeFrom = r.perReel.smokeFrom
            if (smokeFrom != null && d >= 0.3f) every(E_SMOKE, lerp(1100f, 380f, d), dt) {
                val sprite = if (d < 0.55f) Sprite.SMOKE_LIGHT else if (d < 0.8f) Sprite.SMOKE_GREY else Sprite.SMOKE_BLACK
                smoke(sprite, smokeFrom.x, smokeFrom.y, (random.nextFloat() - 0.5f) * 0.08f, -0.34f, 1500, 0.1f, 0.3f + 0.15f * d, 0.8f, 0.05f)
            }
            if (hurtWeight > 0.5f) hurtEffect(d, dt)
            if (r.hurt.move == HurtMove.SPUTTER && hurtWeight > 0.5f) sputterPuff(g)
        } else if (finalDone) {
            val then = r.finale.then
            if (then == After.FLAME || then == After.SMOKE) every(E_FINAL, if (then == After.FLAME) 520f else 420f, dt) {
                bodyPoint(r.finale.at.x, r.finale.at.y, -0.14f)
                smokeAt(Sprite.SMOKE_BLACK, ox, oy, (random.nextFloat() - 0.5f) * 0.06f, -0.36f, 1600, 0.1f, 0.34f, 0.75f, 0.05f)
            }
            if (r.dead == DeadMove.SPUTTER) sputterPuff(g)
        }
    }

    private fun hurtEffect(d: Float, dt: Long) {
        val at = recipe.hurt.at ?: DEFAULT_AT
        when (recipe.hurt.effect) {
            Effect.SWEAT -> every(E_HURT, lerp(1300f, 450f, d), dt) {
                bodyPoint(at.x, at.y)
                drop(Sprite.SWEAT, ox + (random.nextFloat() - 0.5f) * W * 0.1f, oy, if (at.x < 0.5f) -0.12f else 0.12f, 0.12f, 700)
            }
            Effect.SMOKE -> every(E_HURT, lerp(1000f, 380f, d), dt) {
                smoke(if (d < 0.75f) Sprite.SMOKE_GREY else Sprite.SMOKE_BLACK, at.x, at.y, (random.nextFloat() - 0.5f) * 0.08f, -0.34f, 1500, 0.08f, 0.28f + 0.12f * d, 0.8f, 0.05f)
            }
            Effect.STEAM -> every(E_HURT, 800f, dt) {
                steamSide = -steamSide
                smoke(Sprite.SMOKE_LIGHT, at.x + 0.12f * steamSide, at.y, 0.22f * steamSide, -0.3f, 900, 0.06f, 0.2f, 0.85f, 0.02f)
            }
            Effect.TEARS -> every(E_HURT, lerp(1500f, 600f, d), dt) {
                bodyPoint(at.x, at.y)
                drop(Sprite.TEAR, ox, oy, (random.nextFloat() - 0.5f) * 0.06f, 0.09f, 650)
            }
            else -> Unit
        }
    }

    // One puff per cough, on the beat the sputter move uses
    private fun sputterPuff(g: Long) {
        val k = g / SPUTTER_MS
        if (k == cough) return
        cough = k
        val at = recipe.perReel.smokeFrom ?: recipe.idle.at ?: DEFAULT_AT
        smoke(if (finalActive) Sprite.SMOKE_BLACK else Sprite.SMOKE_GREY, at.x, at.y, (random.nextFloat() - 0.5f) * 0.1f, -0.3f, 1100, 0.1f, 0.3f, 0.85f, 0.03f)
    }

    private fun exclaim() {
        bodyTop()
        particles.spawn(Sprite.BANG, ox + W * 0.24f, oy + W * 0.02f, 0f, -W * 0.09f, 0f, 850, W * 0.2f, W * 0.24f, rot = 11.5f)
    }

    // Velocities and sizes in widget widths (a second), as in the lab
    private fun smoke(sprite: Sprite, x: Float, y: Float, vx: Float, vy: Float, life: Long, s0: Float, s1: Float, a0: Float, sway: Float) {
        bodyPoint(x, y)
        smokeAt(sprite, ox, oy, vx, vy, life, s0, s1, a0, sway)
    }

    private fun smokeAt(sprite: Sprite, x: Float, y: Float, vx: Float, vy: Float, life: Long, s0: Float, s1: Float, a0: Float, sway: Float) {
        particles.spawn(
            sprite, x, y, vx * W, vy * W, 0f, life, s0 * W, s1 * W, rot = random.nextFloat() * 360,
            spin = (random.nextFloat() - 0.5f) * SMOKE_SPIN, alpha0 = a0, sway = sway * W, phase = random.nextFloat() * 6, fadeIn = true,
        )
    }

    private fun drop(sprite: Sprite, x: Float, y: Float, vx: Float, size: Float, life: Long) {
        particles.spawn(sprite, x, y, vx * W, 0f, 1.4f * W, life, W * size, W * size * 0.85f, fadeIn = true)
    }

    // fromX/fromY: where the hit came from, so the burst sprays back that way; NaN for all round
    private fun burstAt(kind: Burst, x: Float, y: Float, n: Int, mul: Float, fromX: Float = Float.NaN, fromY: Float = Float.NaN) {
        if (kind == Burst.NONE) return
        val c = BURSTS[kind.ordinal]
        val base = if (fromX.isNaN()) Float.NaN else atan2(fromY - y, fromX - x)
        repeat(n) {
            val a = if (base.isNaN()) random.nextFloat() * TAU else base + (random.nextFloat() - 0.5f) * 2.4f
            val v = W * c.speed * mul * (0.6f + random.nextFloat() * 0.6f)
            particles.spawn(
                c.sprite, x, y, cos(a) * v, sin(a) * v, c.gravity * W, (c.life * (0.8f + random.nextFloat() * 0.4f)).toLong(),
                c.size0 * W, c.size1 * W, rot = random.nextFloat() * 360, spin = if (c.spin) (random.nextFloat() - 0.5f) * BURST_SPIN else 0f, alpha0 = c.alpha,
            )
        }
    }

    // ---------- frame rate ----------

    private fun delayFor(now: Long, g: Long): Long {
        if (pool.any { it.active } || throwerRun?.showing(g) == true) return FAST_FRAME_DELAY_MS
        val reacting = now < hitStopUntil || flash > 0.01f || g - springT0 < 650 || trauma > 0.01f || brace > 0 ||
            abs(damage - damageFraction(count, limit)) > 0.003f || (finalActive && !finalDone) || (!resting && g - wake.wokeAt < 420) ||
            residueBorn.any { it != NEVER && g - it < 800 } || particles.hasBursts
        if (reacting) return REACT_FRAME_DELAY_MS
        val dozing = !finalActive && wake.level > 0 && wake.canDoze(count, limit)
        if (amplitude > 0 || particles.count > 0 || dozing) return if (alwaysOn) ALWAYS_ON_DELAY_MS else IDLE_DELAY_MS
        return 0
    }

    private class BurstStyle(val sprite: Sprite, val speed: Float, val size0: Float, val size1: Float, val life: Long, val gravity: Float, val alpha: Float, val spin: Boolean)

    private companion object {
        const val NEVER = Long.MIN_VALUE / 2
        const val MAX_IN_FLIGHT = 3
        const val HIT_STOP_MS = 90L
        // How far beside the widget the near templates start
        const val SPAWN_DP = 36f
        const val IDLE_WINDOW_MS = 10_000L
        const val START_IDLE_MS = 4000L
        const val IDLE_DELAY_MS = 240L
        const val ALWAYS_ON_DELAY_MS = 490L
        const val MAX_DT_MS = 1100L
        const val DAMAGE_TAU_MS = 110f
        const val MARK_GROW_MS = 420f
        const val FLASH = 0.55f
        const val FLASH_MS = 70f
        const val SPUTTER_MS = 1700L
        const val TAU = (2 * PI).toFloat()
        // The lab's spins in radians per ms, as degrees per second
        const val SMOKE_SPIN = 0.002f * 1000 * 57.29578f
        const val BURST_SPIN = 0.02f * 1000 * 57.29578f

        const val ANIM_NONE = 0
        const val ANIM_POP = 1
        const val ANIM_SETTLE = 2
        const val ANIM_FROM = 3

        const val E_ZZZ = 0
        const val E_EXHAUST = 1
        const val E_WISP = 2
        const val E_SWEAT = 3
        const val E_SMOKE = 4
        const val E_HURT = 5
        const val E_FINAL = 6
        const val EMITTERS = 7

        // How long each outcome shows after landing
        val AFTER_MS = mapOf(
            Outcome.BOUNCE to 320L, Outcome.FLY_OFF to 320L, Outcome.RETRACT to 170L, Outcome.SWALLOW to 110L,
            Outcome.FLASH to 130L, Outcome.VANISH to 0L, Outcome.TO_RESIDUE to 0L,
        )
        // Where the thrown art points, as an angle (y down)
        val TIP_ANGLE = mapOf(
            Tip.UP to (-PI / 2).toFloat(), Tip.DOWN to (PI / 2).toFloat(), Tip.LEFT to PI.toFloat(), Tip.RIGHT to 0f,
            Tip.UP_RIGHT to (-PI / 4).toFloat(), Tip.UP_LEFT to (-3 * PI / 4).toFloat(), Tip.DOWN_RIGHT to (PI / 4).toFloat(), Tip.DOWN_LEFT to (3 * PI / 4).toFloat(),
        )
        fun degrees(radians: Float): Float = radians * 57.29578f

        val DEFAULT_ZZZ = Pt(0.72f, 0.28f)
        val DEFAULT_AT = Pt(0.5f, 0.3f)
        val HURT_BURST = mapOf(Effect.SWEAT to Burst.SWEAT, Effect.TEARS to Burst.SWEAT, Effect.SMOKE to Burst.DUST, Effect.STEAM to Burst.DUST)
        val BURSTS = Burst.entries.map {
            when (it) {
                Burst.NONE, Burst.DUST -> BurstStyle(Sprite.DUST, 0.9f, 0.12f, 0.3f, 420, 0f, 0.85f, false)
                Burst.SPARKS -> BurstStyle(Sprite.SPARK, 1.9f, 0.13f, 0.05f, 300, 3f, 1f, false)
                Burst.FEATHERS -> BurstStyle(Sprite.FEATHER, 0.8f, 0.17f, 0.17f, 900, 0.5f, 1f, true)
                Burst.STARS -> BurstStyle(Sprite.STAR, 1.3f, 0.13f, 0.07f, 520, 0f, 1f, true)
                Burst.SWEAT -> BurstStyle(Sprite.SWEAT, 0.9f, 0.14f, 0.1f, 480, 2.5f, 1f, false)
            }
        }

        fun toward(cur: Float, target: Float, dtMs: Long, tau: Float): Float = target + (cur - target) * exp(-dtMs / tau)
        fun stepTo(cur: Float, target: Float, step: Float): Float = if (cur < target) minOf(target, cur + step) else maxOf(target, cur - step)
        fun noise(t: Float, k: Int): Float = sin(t * 13.1f + k * 1.7f) * 0.5f + sin(t * 29.7f + k * 3.1f) * 0.3f + sin(t * 47.3f + k * 5.3f) * 0.2f
    }
}
