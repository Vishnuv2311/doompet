package dev.vishnuv.realitycheck.ui.builder

import dev.vishnuv.realitycheck.scene.frames.SceneFile

// One clip on the redo screen. frames: each picture once, to pick from. playing: as the clip plays, repeats included.
data class ClipRow(val name: String, val frames: List<Int>, val playing: List<Int>, val fps: Float)

// In the order the scene tells its story: the stages, then the throw, then any clip neither names, so every
// frame can be reached
fun clipRows(scene: SceneFile): List<ClipRow> {
    val told = scene.stages.flatMap { listOfNotNull(it.idle, it.hit, it.enter) } +
        listOfNotNull(scene.toss?.thrower?.clip, scene.toss?.thrown?.clip, scene.toss?.after?.clip)
    return (told + scene.clips.keys).distinct().mapNotNull { name ->
        scene.clips[name]?.let { ClipRow(name, it.frames.distinct(), it.frames, it.fps) }
    }
}
