package dev.vishnuv.realitycheck.scene.frames

import dev.vishnuv.realitycheck.scene.FAST_FRAME_DELAY_MS
import kotlin.math.ceil
import kotlin.random.Random

// One drawn thing in screen px: its centre, size, rotation in degrees, whether it is mirrored, and which
// frame id to draw. Written in place each frame.
class ActorPose {
    var visible = false
    var x = 0f
    var y = 0f
    var size = 0f
    var rotation = 0f
    var flip = false
    var frame = 0
}

// Plays a frame scene: decides what the victim, the thrower and the thrown things show at any moment,
// from the scene file, today's count and the limit. Nothing about any one scene is coded here. Pure
// Kotlin with times in ms on the overlay's clock, so it runs under a fake clock in tests; a frame
// allocates nothing. The scene must be valid (SceneFile.problems() empty).
class FramePlayer(val scene: SceneFile, geo: Geometry, private val seed: Int) {
    var geo = geo
        private set

    // Keep scenes moving: the idle clip never stops
    var alwaysOn = false

    // Battery saver: every clip plays from the fewest-frames copy of the scene. Its clips have the same
    // lengths, so switching mid-clip or mid-volley keeps every time.
    var fewest = false
        set(value) {
            field = value
            clip = clipOf(clipName)
        }
    private val lean = scene.showing(scene.fewestFrames())

    var stage = 0
        private set
    var victimFrame = 0
        private set
    var volleyEdge: Edge? = null
        private set
    val thrower = ActorPose()
    val shots = Array(MAX_SHOTS) { ActorPose() }

    private val toss = scene.toss
    private val side = stageRect(geo, scene.box).let { it.right - it.left }
    // Where thrown things land, in screen px (the overlay sizes the volley window from it)
    var hitX = 0f
        private set
    var hitY = 0f
        private set
    private val throwerName = toss?.thrower?.clip
    private val throwerClip: Clip? get() = if (throwerName == null) null else clipOf(throwerName)
    private val throwerMs = throwerClip?.let(::clipMs) ?: 0L
    private val releaseMs = throwerClip?.let { ceil(toss!!.thrower!!.release * 1000.0 / it.fps).toLong() } ?: 0L
    private val throwerPx = (toss?.thrower?.size ?: 0f) * geo.widgetPx
    private val thrownName = toss?.thrown?.clip
    private val thrownClip: Clip? get() = if (thrownName == null) null else clipOf(thrownName)
    private val thrownPx = (toss?.thrown?.size ?: 0f) * geo.widgetPx
    private val after = toss?.after
    private val afterName = after?.clip
    private val afterClip: Clip? get() = if (afterName == null) null else clipOf(afterName)

    private var count = 0
    private var limit = 1

    // The count the victim stands at: it reaches the latest count when a shot lands
    var landedCount = 0
        private set

    // The victim's clip: idle clips loop, hit and enter clips play once and then the stage's idle starts
    private var clipName = scene.stages[0].idle
    private var clip: Clip = scene.clips.getValue(clipName)
    private var clipStart = 0L
    private var clipOnce = false
    // The clip playing is a stage's enter clip (the death, say): a later landing in that stage doesn't cut it
    private var playingEnter = false
    private var idleUntil = NEVER
    // Motion went off: no idle or keep-moving until the next animated hit
    private var resting = false

    // The thrower plays its clip once per throw, back to back, from throwerFirst to throwerLast + throwerMs
    private var throwerFirst = NEVER
    private var throwerLast = NEVER
    private var lastRelease = NEVER

    // Shots in parallel arrays, by slot
    private val used = BooleanArray(MAX_SHOTS)
    private val arrived = BooleanArray(MAX_SHOTS)
    private val releaseAt = LongArray(MAX_SHOTS)
    private val arriveAt = LongArray(MAX_SHOTS)
    private val doneAt = LongArray(MAX_SHOTS)
    private val fromX = FloatArray(MAX_SHOTS)
    private val fromY = FloatArray(MAX_SHOTS)
    private val xy = XY()

    init {
        placeHit(geo)
    }

    // The latest time seen. Reels are stamped when they arrive and frames with their vsync time, which can
    // be a little earlier, so time never runs backwards in here.
    private var lastNow = NEVER

    private fun placeHit(g: Geometry) {
        val box = stageRect(g, scene.box)
        hitX = box.left + (toss?.thrown?.to?.x ?: 0.5f) * side
        hitY = box.top + (toss?.thrown?.to?.y ?: 0.5f) * side
    }

    private fun advance(now: Long): Long {
        if (now > lastNow) lastNow = now
        return lastNow
    }

    // A reel app came to the front: today's stage, its idle for a few seconds
    fun start(count: Int, limit: Int, now: Long) {
        val t = advance(now)
        this.count = count
        this.limit = limit
        landedCount = count
        stage = stageFor(scene, count, limit)
        dropVolley()
        playIdle(t)
        idleUntil = t + SHOW_IDLE_MS
        resting = false
        update(t)
    }

    // A reel was counted. animate: the phone can afford motion now.
    fun hit(count: Int, limit: Int, now: Long, animate: Boolean) {
        val t = advance(now)
        // The first reel after midnight: a new day
        if (count < this.count) start(count, limit, t)
        // Shots that ended since the last frame free their slots first
        update(t)
        this.count = count
        this.limit = limit
        if (!animate) {
            landedCount = count
            stage = stageFor(scene, count, limit)
            playIdle(t)
            idleUntil = NEVER
            resting = true
            victimFrame = clip.frames[0]
            update(t)
            return
        }
        resting = false
        val toss = toss
        when {
            toss == null -> land(t)
            activeShots(t) < MAX_SHOTS -> throwAt(toss, t)
            // No slot for a throw, and no shot left in the air to bring the new count when it lands
            !shotInFlight() -> land(t)
        }
        update(t)
    }

    // The user poked the victim: its idle for a few seconds, as when it appears. False during a volley, which it
    // leaves alone. A hit clip plays on, and the idle after a hit isn't shortened.
    fun poke(now: Long): Boolean {
        val t = advance(now)
        if (volleyActive(t)) return false
        // A held frame starts its idle from the top; one already moving carries on
        if (!victimMoving(t)) playIdle(t)
        idleUntil = maxOf(idleUntil, t + SHOW_IDLE_MS)
        resting = false
        update(t)
        return true
    }

    // The widget moved. Anything in the air is dropped: the overlay lands it first (landNow).
    fun moveTo(g: Geometry) {
        geo = g
        placeHit(g)
        dropVolley()
    }

    // A drag is about to move the widget: what's in the air lands now, with the latest count
    fun landNow(now: Long) {
        val t = advance(now)
        update(t)
        val flying = shotInFlight()
        dropVolley()
        if (flying) land(t)
        update(t)
    }

    fun step(now: Long): Boolean {
        val t = advance(now)
        update(t)
        return frameDelayMs(t) > 0
    }

    fun stop() {
        dropVolley()
        idleUntil = NEVER
    }

    // How long until the picture changes; 0 when nothing more will change on its own
    fun frameDelayMs(time: Long): Long {
        val now = maxOf(time, lastNow)
        var d = Long.MAX_VALUE
        for (i in 0 until MAX_SHOTS) {
            if (!used[i]) continue
            if (now < releaseAt[i]) d = minOf(d, releaseAt[i] - now)
            else if (now < doneAt[i]) d = minOf(d, FAST_FRAME_DELAY_MS)
        }
        val throwerClip = throwerClip
        if (throwerClip != null && throwerShowing(now)) {
            val elapsed = throwerElapsed(now)
            val c = msToChange(throwerClip, elapsed, loop = false)
            if (c > 0) d = minOf(d, c)
            // The next queued throw starts its wind-up at the end of this one
            val nextPlay = throwerMs - elapsed
            if (now + nextPlay < throwerLast + throwerMs) d = minOf(d, nextPlay)
            d = minOf(d, throwerLast + throwerMs - now)
        }
        if (victimMoving(now)) {
            val elapsed = now - clipStart
            val c = msToChange(clip, elapsed, loop = !clipOnce)
            if (c > 0) d = minOf(d, c)
            if (clipOnce) d = minOf(d, clipMs(clip) - elapsed)
        }
        return if (d == Long.MAX_VALUE) 0L else d.coerceAtLeast(MIN_FRAME_DELAY_MS)
    }

    fun volleyActive(time: Long): Boolean {
        val now = maxOf(time, lastNow)
        for (i in 0 until MAX_SHOTS) if (used[i] && now < doneAt[i]) return true
        return throwerShowing(now)
    }

    private fun update(now: Long) {
        // Shots that have landed, in the order they landed
        while (true) {
            var next = -1
            for (i in 0 until MAX_SHOTS) if (used[i] && !arrived[i] && arriveAt[i] <= now && (next < 0 || arriveAt[i] < arriveAt[next])) next = i
            if (next < 0) break
            arrived[next] = true
            land(arriveAt[next])
        }
        for (i in 0 until MAX_SHOTS) if (used[i] && arrived[i] && now >= doneAt[i]) used[i] = false

        if (clipOnce && now - clipStart >= clipMs(clip)) {
            val end = clipStart + clipMs(clip)
            playIdle(end)
        }
        if (victimMoving(now)) victimFrame = clipFrame(clip, now - clipStart, loop = !clipOnce)

        posThrower(now)
        for (i in 0 until MAX_SHOTS) posShot(i, now)
    }

    // A shot lands (or a scene without a throw is hit) at t: the stage from the latest count, its reaction
    private fun land(t: Long) {
        landedCount = count
        val newStage = stageFor(scene, count, limit)
        val s = scene.stages[newStage]
        val changed = newStage != stage
        val name = if (changed) s.enter ?: s.hit else s.hit
        stage = newStage
        when {
            // An enter clip (the death, say) plays to its end; a later landing in the same stage waits it out
            !changed && playingEnter && clipOnce -> Unit
            name != null -> {
                clipName = name
                clip = clipOf(name)
                clipStart = t
                clipOnce = true
                playingEnter = changed && s.enter != null
            }
            changed -> playIdle(t)
        }
        // With motion off, a shot still in the air lands and reacts, but the idle doesn't start again
        if (!resting) idleUntil = t + HIT_IDLE_MS
    }

    private fun throwAt(t: Throw, now: Long) {
        if (volleyEdge == null || !volleyActive(now)) {
            val offset = if (throwerClip != null) -throwerPx / 2 else thrownPx
            volleyEdge = chooseEdge(t.edges, hitX, hitY, geo.screenW, geo.screenH, geo.widgetPx, offset, Random(seed * 31 + count))
        }
        val edge = volleyEdge ?: return
        var slot = 0
        while (slot < MAX_SHOTS && used[slot]) slot++
        if (slot == MAX_SHOTS) return
        val release = if (throwerClip != null) {
            val start = if (throwerShowing(now)) maxOf(now, throwerLast + throwerMs) else now
            if (!throwerShowing(now)) throwerFirst = start
            throwerLast = start
            start + releaseMs
        } else {
            val r = if (lastRelease == NEVER) now else maxOf(now, lastRelease + THROW_GAP_MS)
            lastRelease = r
            r
        }
        used[slot] = true
        arrived[slot] = false
        releaseAt[slot] = release
        arriveAt[slot] = release + t.thrown.ms
        doneAt[slot] = arriveAt[slot] + (after?.ms ?: 0)
        fromX[slot] = edge.x
        fromY[slot] = edge.y
    }

    private fun posThrower(now: Long) {
        val c = throwerClip
        val edge = volleyEdge
        if (c == null || edge == null || !throwerShowing(now)) { thrower.visible = false; return }
        thrower.visible = true
        thrower.x = edge.x
        thrower.y = edge.y
        thrower.size = throwerPx
        thrower.rotation = 0f
        thrower.flip = when (toss?.thrower?.faces) {
            Faces.RIGHT -> hitX < edge.x
            Faces.LEFT -> hitX > edge.x
            else -> false
        }
        thrower.frame = clipFrame(c, throwerElapsed(now), loop = false)
    }

    private fun posShot(i: Int, now: Long) {
        val pose = shots[i]
        val t = toss
        val c = thrownClip
        if (!used[i] || t == null || c == null || now < releaseAt[i] || now >= doneAt[i]) { pose.visible = false; return }
        pose.visible = true
        pose.size = thrownPx
        val th = t.thrown
        val a = after
        if (now < arriveAt[i] || a == null) {
            val p = (now - releaseAt[i]).toFloat() / th.ms
            pathPos(fromX[i], fromY[i], hitX, hitY, th.lift, p, xy)
            pose.rotation = if (th.turns) pathAngle(fromX[i], fromY[i], hitX, hitY, th.lift, p) else 0f
            pose.frame = clipFrame(c, now - releaseAt[i], loop = true)
        } else {
            val q = (now - arriveAt[i]).toFloat() / a.ms
            val toX = hitX + a.dx * side
            val toY = hitY + a.dy * side
            pathPos(hitX, hitY, toX, toY, a.lift, q, xy)
            pose.rotation = if (th.turns) pathAngle(hitX, hitY, toX, toY, a.lift, q) else 0f
            pose.frame = afterClip?.let { clipFrame(it, now - arriveAt[i], loop = false) } ?: clipFrame(c, now - releaseAt[i], loop = true)
        }
        pose.x = xy.x
        pose.y = xy.y
        pose.flip = false
    }

    private fun playIdle(t: Long) {
        clipName = scene.stages[stage].idle
        clip = clipOf(clipName)
        clipStart = t
        clipOnce = false
        playingEnter = false
    }

    private fun clipOf(name: String): Clip = (if (fewest) lean else scene).clips.getValue(name)

    private fun victimMoving(now: Long) = clipOnce || now < idleUntil || (alwaysOn && !resting)

    private fun throwerShowing(now: Long) = throwerLast != NEVER && now >= throwerFirst && now < throwerLast + throwerMs

    // Into the thrower's current clip: its throws play back to back from throwerFirst
    private fun throwerElapsed(now: Long) = if (throwerMs > 0) (now - throwerFirst) % throwerMs else 0L

    private fun shotInFlight(): Boolean {
        for (i in 0 until MAX_SHOTS) if (used[i] && !arrived[i]) return true
        return false
    }

    private fun activeShots(now: Long): Int {
        var n = 0
        for (i in 0 until MAX_SHOTS) if (used[i] && now < doneAt[i]) n++
        return n
    }

    private fun dropVolley() {
        used.fill(false)
        throwerFirst = NEVER
        throwerLast = NEVER
        lastRelease = NEVER
        volleyEdge = null
        thrower.visible = false
        for (s in shots) s.visible = false
    }

    companion object {
        const val SHOW_IDLE_MS = 4000L
        const val HIT_IDLE_MS = 10_000L
        const val MAX_SHOTS = 3
        const val THROW_GAP_MS = 300L
        const val MIN_FRAME_DELAY_MS = 16L
        private const val NEVER = Long.MIN_VALUE
    }
}
