package dev.vishnuv.realitycheck.pack

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// A .doompet file: a zip holding manifest.json and the images it names. Packs come from other people,
// so reading one trusts nothing: sizes are counted while streaming, names are whitelisted, every file
// must be listed and hashed, and image sizes are read from headers without decoding any pixels.

@Serializable
data class ProjectileSpec(
    val image: String,
    // SPIN tumbles (stones); ALONG_PATH points where it flies, the art's own direction given by angle
    val motion: String = SPIN,
    val angle: Float = 0f,
) {
    companion object {
        const val SPIN = "SPIN"
        const val ALONG_PATH = "ALONG_PATH"
    }
}

@Serializable
data class PackManifest(
    val format: String = FORMAT,
    // Major version: a reader rejects any schema it doesn't know
    val schema: Int = SCHEMA,
    val minRenderer: Int = 1,
    val id: String,
    val name: String,
    val revision: Int = 1,
    val template: String = "THROW_ARC",
    // Intact first, final last; 2 to 5 images
    val stages: List<String>,
    val projectile: ProjectileSpec,
    val decal: String? = null,
    // left, top, right, bottom as fractions of a stage image
    val hitRegion: List<Float>,
    // SHA-256 (hex) of every file in the pack
    val files: Map<String, String> = emptyMap(),
    // How the scene moves on its own: CREATURE, OBJECT or STILL
    val life: String = "OBJECT",
    // A stage's extra frame (eyes closed, flag flipped), shown for a moment now and then: stage -> image
    val alts: Map<String, String> = emptyMap(),
) {
    val images: List<String> get() = stages + alts.values + projectile.image + listOfNotNull(decal)

    companion object {
        const val FORMAT = "doompet"
        const val SCHEMA = 1
        const val RENDERER = 1
        val TEMPLATES = setOf("THROW_ARC")
        val LIFE = setOf("CREATURE", "OBJECT", "STILL")

        fun parse(bytes: ByteArray): PackManifest = json.decodeFromString(serializer(), bytes.decodeToString())
    }
}

class Pack(val manifest: PackManifest, val files: Map<String, ByteArray>)

sealed interface PackRead {
    data class Ok(val pack: Pack) : PackRead
    data class Rejected(val reason: String) : PackRead
}

data class PackLimits(
    // Manifest, 5 stages, 5 extra frames, projectile, mark, and a little room
    val maxEntries: Int = 16,
    val maxEntryBytes: Int = 3 * 1024 * 1024,
    val maxTotalBytes: Int = 12 * 1024 * 1024,
    val maxImageSide: Int = 1024,
)

private const val MANIFEST = "manifest.json"
private val NAME = Regex("""[a-z0-9_]{1,40}\.(png|webp)""")
private val ID = Regex("""[A-Za-z0-9-]{8,64}""")
private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

private class Reject(reason: String) : Exception(reason)

object PackReader {
    fun read(input: InputStream, limits: PackLimits = PackLimits()): PackRead = try {
        PackRead.Ok(validate(entries(input, limits), limits))
    } catch (e: Reject) {
        PackRead.Rejected(e.message ?: "invalid pack")
    } catch (e: Exception) {
        // A malformed zip or manifest is a rejection, never a crash
        PackRead.Rejected("unreadable pack: ${e.javaClass.simpleName}")
    }

    private fun entries(input: InputStream, limits: PackLimits): Map<String, ByteArray> {
        val entries = LinkedHashMap<String, ByteArray>()
        var total = 0L
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                if (entry.isDirectory || (name != MANIFEST && !NAME.matches(name))) throw Reject("bad entry name: $name")
                if (name in entries) throw Reject("duplicate entry: $name")
                if (entries.size >= limits.maxEntries) throw Reject("too many entries")
                val bytes = readCapped(zip, limits.maxEntryBytes) ?: throw Reject("entry too large: $name")
                total += bytes.size
                if (total > limits.maxTotalBytes) throw Reject("pack too large")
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
        if (manifest.schema != PackManifest.SCHEMA) throw Reject("unsupported schema ${manifest.schema}")
        if (manifest.minRenderer > PackManifest.RENDERER) throw Reject("needs a newer DoomPet")
        if (manifest.template !in PackManifest.TEMPLATES) throw Reject("unknown template ${manifest.template}")
        if (!ID.matches(manifest.id)) throw Reject("bad id")
        if (manifest.name.isBlank() || manifest.name.length > 40) throw Reject("bad name")
        if (manifest.stages.size !in 2..5 || manifest.stages.toSet().size != manifest.stages.size) throw Reject("needs 2 to 5 stages")
        if (manifest.projectile.motion !in setOf(ProjectileSpec.SPIN, ProjectileSpec.ALONG_PATH)) throw Reject("bad projectile motion")
        if (manifest.life !in PackManifest.LIFE) throw Reject("unknown life ${manifest.life}")
        if (!manifest.stages.containsAll(manifest.alts.keys)) throw Reject("extra frame for something that isn't a stage")
        val region = manifest.hitRegion
        if (region.size != 4 || region.any { it !in 0f..1f } || region[0] >= region[2] || region[1] >= region[3]) throw Reject("bad hit region")

        val files = entries - MANIFEST
        if (files.keys != manifest.files.keys) throw Reject("files don't match the manifest")
        if (!files.keys.containsAll(manifest.images)) throw Reject("missing images")
        for ((name, bytes) in files) {
            if (sha256(bytes) != manifest.files[name]) throw Reject("hash mismatch: $name")
            val (w, h) = ImageHeader.size(bytes) ?: throw Reject("not an image: $name")
            if (w < 1 || h < 1 || w > limits.maxImageSide || h > limits.maxImageSide) throw Reject("image too large: $name")
        }
        return Pack(manifest, files)
    }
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
