package dev.vishnuv.realitycheck.scene.frames

import kotlin.math.ceil
import kotlin.math.floor

// Which stage today's count shows: the last one whose start is at or below count / limit. At or past the
// limit it is the last stage, the end. A limit below 1 counts as 1.
fun stageFor(scene: SceneFile, count: Int, limit: Int): Int {
    val stages = scene.stages
    val l = limit.coerceAtLeast(1)
    if (count >= l) return stages.lastIndex
    val f = count.toFloat() / l
    var stage = 0
    for (i in stages.indices) if (stages[i].from <= f) stage = i
    return stage
}

// How long a clip takes to play once
fun clipMs(clip: Clip): Long = ceil(clip.frames.size * 1000.0 / clip.fps).toLong()

// The frame id a clip shows elapsedMs after it started: a looping clip wraps, one played once holds its last
fun clipFrame(clip: Clip, elapsedMs: Long, loop: Boolean): Int = clip.frames[index(clip, position(clip, elapsedMs), loop)]

// Milliseconds until clipFrame shows a different picture (held frames are skipped), or -1 if it never will
fun msToChange(clip: Clip, elapsedMs: Long, loop: Boolean): Long {
    val n = clip.frames.size
    val pos = position(clip, elapsedMs)
    val now = clip.frames[index(clip, pos, loop)]
    val last = if (loop) pos + n else (n - 1).toLong()
    var q = pos + 1
    while (q <= last) {
        if (clip.frames[index(clip, q, loop)] != now) return ceil(q * 1000.0 / clip.fps).toLong() - elapsedMs
        q++
    }
    return -1
}

// Position in the clip's entries, not wrapped; the tiny nudge keeps a boundary time on its own entry
private fun position(clip: Clip, elapsedMs: Long): Long = floor(elapsedMs.coerceAtLeast(0) * clip.fps / 1000.0 + 1e-9).toLong()

private fun index(clip: Clip, position: Long, loop: Boolean): Int {
    val n = clip.frames.size
    return if (loop) (position % n).toInt() else position.coerceAtMost(n - 1L).toInt()
}
