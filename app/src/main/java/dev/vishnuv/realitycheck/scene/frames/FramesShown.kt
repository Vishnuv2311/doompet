package dev.vishnuv.realitycheck.scene.frames

// Showing fewer frames than a scene has (the "Frames shown" setting), so a scene draws less and still
// makes sense. The scene keeps its n highest-weight frames (ties: the earlier frame), and always each
// clip's highest-weight frame (ties: the clip's earlier entry) so no clip goes blank; those set the fewest.
// A skipped frame's time goes to the kept frame before it, so clips keep their length: hits land and falls
// end at the same moments, only with fewer picture changes. The file itself never changes.

const val MAX_WEIGHT = 100

fun SceneFile.weight(frame: Int): Int = weights?.getOrNull(frame) ?: MAX_WEIGHT

// The frames some clip shows: what the setting counts
fun SceneFile.shownFrames(): Int = usedFrames().size

fun SceneFile.fewestFrames(): Int = clipTops().size

// Which frames show when n of them do; n is held between the fewest and all
fun SceneFile.keptFrames(n: Int): BooleanArray {
    val kept = BooleanArray(frames.size)
    val tops = clipTops()
    tops.forEach { kept[it] = true }
    var left = n.coerceAtMost(shownFrames()) - tops.size
    // A stable sort keeps tied frames in id order
    for (f in usedFrames().sortedByDescending { weight(it) }) {
        if (left <= 0) break
        if (!kept[f]) { kept[f] = true; left-- }
    }
    return kept
}

// The scene with only n frames showing: each skipped clip entry plays the kept frame before it
fun SceneFile.showing(n: Int): SceneFile {
    if (n >= shownFrames()) return this
    val kept = keptFrames(n)
    return copy(
        clips = clips.mapValues { (_, c) ->
            var last = c.frames.first { kept[it] }
            c.copy(frames = c.frames.map { f -> if (kept[f]) f.also { last = it } else last })
        },
    )
}

private fun SceneFile.usedFrames(): List<Int> = clips.values.flatMapTo(sortedSetOf()) { it.frames }.toList()

// maxBy takes the first of tied entries
private fun SceneFile.clipTops(): Set<Int> = clips.values.mapTo(HashSet()) { c -> c.frames.maxBy { weight(it) } }
