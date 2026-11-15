package dev.vishnuv.realitycheck.pack

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.scene.frames.ParsedScene
import dev.vishnuv.realitycheck.scene.frames.SceneFile
import dev.vishnuv.realitycheck.scene.frames.parseScene
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

// A scene plan the user's AI wrote (a .json in its zip), read loosely, and the frames that go with it.
sealed interface SceneText {
    // json: rewritten so its frames carry the names a pack may hold
    data class Ok(val json: String, val scene: SceneFile) : SceneText
    data class Bad(val problems: List<String>) : SceneText
}

// AIs wrap their JSON in a code fence and words, and name frames whatever they like. Frames are matched to
// pictures by position, so the names don't matter and get replaced.
fun readSceneText(pasted: String): SceneText {
    val start = pasted.indexOf('{')
    val end = pasted.lastIndexOf('}')
    if (start < 0 || end < start) return SceneText.Bad(listOf(NOT_A_SCENE))
    val root = try {
        Json.parseToJsonElement(pasted.substring(start, end + 1)) as? JsonObject
    } catch (_: SerializationException) {
        null
    } catch (_: StackOverflowError) {
        // Brackets nested thousands deep: the parser recurses once per bracket. The text is kept on disk (a shared
        // zip's plan), so a crash here came back at every open of the builder.
        null
    } ?: return SceneText.Bad(listOf(NOT_A_SCENE))
    val frames = root["frames"] as? JsonArray ?: return SceneText.Bad(listOf(str(R.string.scene_draft_it_has_no_list_of)))
    val named = JsonArray(frames.indices.map { JsonPrimitive("f%03d.webp".format(it)) })
    val json = JsonObject(root + ("frames" to named)).toString()
    return when (val parsed = parseScene(json)) {
        is ParsedScene.Ok -> SceneText.Ok(json, parsed.scene)
        is ParsedScene.Bad -> SceneText.Bad(parsed.problems)
    }
}

// frames: WebP bytes in the scene's order. The result goes through the same checks as a pack shared by someone else.
fun buildDraftPack(json: String, frames: List<ByteArray>, id: String): PackRead {
    val scene = (parseScene(json) as? ParsedScene.Ok)?.scene ?: return PackRead.Rejected(NOT_A_SCENE)
    if (frames.size != scene.frames.size) return PackRead.Rejected("the scene has ${scene.frames.size} frames, and you added ${frames.size}")
    val files = LinkedHashMap<String, ByteArray>()
    files[SCENE_FILE] = json.encodeToByteArray()
    scene.frames.forEachIndexed { i, name -> files[name] = frames[i] }
    val manifest = PackManifest(id = id, schema = PackManifest.SCHEMA_FRAMES)
    val bytes = ByteArrayOutputStream().also { PackWriter.write(manifest, files, it) }.toByteArray()
    return PackReader.read(ByteArrayInputStream(bytes))
}

private val NOT_A_SCENE: String get() = str(R.string.scene_draft_that_doesn_t_look_like)
