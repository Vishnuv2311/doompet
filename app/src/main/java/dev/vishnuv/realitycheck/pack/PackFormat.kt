package dev.vishnuv.realitycheck.pack

import dev.vishnuv.realitycheck.scene.frames.MAX_FRAMES
import dev.vishnuv.realitycheck.scene.frames.ParsedScene
import dev.vishnuv.realitycheck.scene.frames.SceneFile
import dev.vishnuv.realitycheck.scene.frames.parseScene
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// A .doompet file: a zip holding manifest.json and the files it names. Packs come from other people,
// so reading one trusts nothing: sizes are counted while streaming, names are whitelisted, every file
// must be listed and hashed, and image sizes are read from headers without decoding any pixels.
// A frame scene: scene.json and its frames, with the manifest only listing them (docs/scene-format/). Schema 1, the
// stage-still packs, is gone; a schema 1 pack is refused.

@Serializable
data class PackManifest(
    val format: String = FORMAT,
    // Major version: a reader rejects any schema it doesn't know
    val schema: Int = SCHEMA_FRAMES,
    val minRenderer: Int = 1,
    val id: String,
    // Comes from the pack's scene.json
    val name: String = "",
    val revision: Int = 1,
    // SHA-256 (hex) of every file in the pack
    val files: Map<String, String> = emptyMap(),
) {
    companion object {
        const val FORMAT = "doompet"
        const val SCHEMA_FRAMES = 2
        const val RENDERER = 1

        fun parse(bytes: ByteArray): PackManifest = json.decodeFromString(serializer(), bytes.decodeToString())
    }
}

// scene: a frame pack's parsed scene.json
class Pack(val manifest: PackManifest, val files: Map<String, ByteArray>, val scene: SceneFile? = null)

// What a person sees before a pack installs, in the order the pack shows it. broken: a frame that won't decode,
// which would only fail later over the reel apps, so it stops the import.
class PackPreviews<T>(val images: List<T>, val broken: String?)

fun <T : Any> previews(pack: Pack, decode: (ByteArray) -> T?): PackPreviews<T> {
    val scene = pack.scene ?: return PackPreviews(emptyList(), null)
    val images = ArrayList<T>(scene.frames.size)
    for (name in scene.frames) images += decode(pack.files.getValue(name)) ?: return PackPreviews(images, name)
    return PackPreviews(images, null)
}

sealed interface PackRead {
    data class Ok(val pack: Pack) : PackRead

    /** [reason] is technical and for logs and tests only; people see words for [problem]. */
    data class Rejected(val reason: String, val problem: PackProblem = PackProblem.DAMAGED) : PackRead
}

/** What a refused pack means to the person holding it. */
enum class PackProblem {
    /** Broken, not a scene, or its parts don't match. */
    DAMAGED,
    /** One of its pictures isn't a picture DoomPet plays. */
    PICTURE,
    /** Over the limits: too many pictures, or too many bytes in all. */
    TOO_BIG,
    /** One picture is over the size a frame may be (pixels or bytes). */
    PICTURE_TOO_BIG,
    /** Made for a newer DoomPet. */
    NEWER,
    /** Made for an early DoomPet that played stills. */
    OLDER,
}

data class PackLimits(
    val maxImageSide: Int = 1024,
    // Manifest, scene.json and its frames. FrameArt keeps a scene's compressed frames in memory,
    // so the total is the most a pack can add there. The test scenes' frames run 2-30 KB.
    val maxSceneEntries: Int = MAX_FRAMES + 2,
    val maxSceneFileBytes: Int = 1024 * 1024,
    val maxSceneBytes: Int = 32 * 1024 * 1024,
)

const val SCENE_FILE = "scene.json"
private const val MANIFEST = "manifest.json"
internal val FILE_NAME = Regex("""[a-z0-9_][a-z0-9_-]{0,39}\.(png|webp)""")
private val ID = Regex("""[A-Za-z0-9-]{8,64}""")
private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

private class Reject(reason: String, val problem: PackProblem = PackProblem.DAMAGED) : Exception(reason)

object PackReader {
    fun read(input: InputStream, limits: PackLimits = PackLimits()): PackRead = try {
        PackRead.Ok(validate(entries(input, limits), limits))
    } catch (e: Reject) {
        // Names in a reason come from the pack, and the reason goes into a dialog: a megabyte of text freezes it
        PackRead.Rejected((e.message ?: "invalid pack").take(MAX_REASON), e.problem)
    } catch (e: Exception) {
        // A malformed zip or manifest is a rejection, never a crash
        PackRead.Rejected("unreadable pack: ${e.javaClass.simpleName}")
    } catch (_: StackOverflowError) {
        PackRead.Rejected("unreadable pack: nested too deeply")
    }

    private fun entries(input: InputStream, limits: PackLimits): Map<String, ByteArray> {
        val entries = LinkedHashMap<String, ByteArray>()
        var total = 0L
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                if (entry.isDirectory || (name != MANIFEST && name != SCENE_FILE && !FILE_NAME.matches(name))) throw Reject("bad entry name: $name")
                if (name in entries) throw Reject("duplicate entry: $name")
                if (entries.size >= limits.maxSceneEntries) throw Reject("too many entries", PackProblem.TOO_BIG)
                val bytes = readCapped(zip, limits.maxSceneFileBytes) ?: throw Reject("entry too large: $name", PackProblem.PICTURE_TOO_BIG)
                total += bytes.size
                if (total > limits.maxSceneBytes) throw Reject("pack too large", PackProblem.TOO_BIG)
                entries[name] = bytes
            }
        }
        return entries
    }

    // Counts what is actually inflated; a zip's own size fields can lie
    private fun readCapped(input: InputStream, max: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) return out.toByteArray()
            if (out.size() + n > max) return null
            out.write(buffer, 0, n)
        }
    }

    private fun validate(entries: Map<String, ByteArray>, limits: PackLimits): Pack {
        val manifest = PackManifest.parse(entries[MANIFEST] ?: throw Reject("no manifest"))
        if (manifest.format != PackManifest.FORMAT) throw Reject("not a DoomPet pack")
        if (manifest.schema != PackManifest.SCHEMA_FRAMES) throw Reject(
            "unsupported schema ${manifest.schema}",
            if (manifest.schema < PackManifest.SCHEMA_FRAMES) PackProblem.OLDER else PackProblem.NEWER,
        )
        if (manifest.minRenderer > PackManifest.RENDERER) throw Reject("needs a newer DoomPet", PackProblem.NEWER)
        if (!ID.matches(manifest.id)) throw Reject("bad id")
        return framePack(manifest, entries, limits)
    }

    private fun framePack(manifest: PackManifest, entries: Map<String, ByteArray>, limits: PackLimits): Pack {
        val text = (entries[SCENE_FILE] ?: throw Reject("no scene.json")).decodeToString()
        val scene = when (val parsed = parseScene(text)) {
            is ParsedScene.Ok -> parsed.scene
            is ParsedScene.Bad -> throw Reject("scene.json: ${parsed.problems.take(MAX_PROBLEMS).joinToString("; ")}")
        }
        val files = entries - MANIFEST
        if (files.keys != manifest.files.keys) throw Reject("files don't match the manifest")
        if (files.keys != scene.frames.toSet() + SCENE_FILE) throw Reject("files don't match scene.json")
        for ((name, bytes) in files) {
            if (sha256(bytes) != manifest.files[name]) throw Reject("hash mismatch: $name")
        }
        for (name in scene.frames) {
            val bytes = files.getValue(name)
            val (w, h) = ImageHeader.size(bytes) ?: throw Reject("not an image: $name", PackProblem.PICTURE)
            if (!ImageHeader.isWebp(bytes)) throw Reject("not a WebP: $name", PackProblem.PICTURE)
            if (w < 1 || h < 1 || w > limits.maxImageSide || h > limits.maxImageSide) throw Reject("bad image size: $name", PackProblem.PICTURE_TOO_BIG)
        }
        return Pack(manifest.copy(name = scene.name), files, scene)
    }

    private const val MAX_PROBLEMS = 3
    private const val MAX_REASON = 400
}

object PackWriter {
    fun write(manifest: PackManifest, files: Map<String, ByteArray>, out: OutputStream) {
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST))
            zip.write(manifestBytes(manifest, files))
            zip.closeEntry()
            for ((name, bytes) in files) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
    }

    fun manifestBytes(manifest: PackManifest, files: Map<String, ByteArray>): ByteArray =
        json.encodeToString(PackManifest.serializer(), manifest.copy(files = files.mapValues { sha256(it.value) }))
            .encodeToByteArray()
}

private fun sha256(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

// Width and height from a PNG or WebP header, without decoding; null when it is neither
object ImageHeader {
    fun isWebp(b: ByteArray): Boolean = b.size >= 12 && b.ascii(0, 4) == "RIFF" && b.ascii(8, 4) == "WEBP"

    fun size(b: ByteArray): Pair<Int, Int>? = when {
        b.size >= 24 && b.startsWith(0x89, 0x50, 0x4e, 0x47) && b.ascii(12, 4) == "IHDR" -> be32(b, 16) to be32(b, 20)
        b.size >= 16 && b.ascii(0, 4) == "RIFF" && b.ascii(8, 4) == "WEBP" -> when (b.ascii(12, 4)) {
            "VP8X" -> if (b.size < 30) null else (le24(b, 24) + 1) to (le24(b, 27) + 1)
            "VP8L" -> if (b.size < 25 || b[20] != 0x2f.toByte()) null else {
                val bits = le32(b, 21)
                ((bits and 0x3fff) + 1) to (((bits shr 14) and 0x3fff) + 1)
            }
            "VP8 " -> if (b.size < 30 || b.u(23) != 0x9d || b.u(24) != 0x01 || b.u(25) != 0x2a) null else
                (le16(b, 26) and 0x3fff) to (le16(b, 28) and 0x3fff)
            else -> null
        }
        else -> null
    }

    private fun ByteArray.u(i: Int) = this[i].toInt() and 0xff
    private fun ByteArray.startsWith(vararg v: Int) = v.indices.all { u(it) == v[it] }
    private fun ByteArray.ascii(at: Int, n: Int) = String(this, at, n, Charsets.US_ASCII)
    private fun be32(b: ByteArray, i: Int) = (b.u(i) shl 24) or (b.u(i + 1) shl 16) or (b.u(i + 2) shl 8) or b.u(i + 3)
    private fun le16(b: ByteArray, i: Int) = b.u(i) or (b.u(i + 1) shl 8)
    private fun le24(b: ByteArray, i: Int) = b.u(i) or (b.u(i + 1) shl 8) or (b.u(i + 2) shl 16)
    private fun le32(b: ByteArray, i: Int) = le24(b, i) or (b.u(i + 3) shl 24)
}
