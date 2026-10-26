package dev.vishnuv.realitycheck.pack

import java.io.File
import java.io.OutputStream
import java.util.UUID

class InstalledPack(val localId: String, val manifest: PackManifest)

// Installed packs, one directory each under root (the app keeps root outside backup). Only validated
// packs come in. Each install gets its own local id, so a pack can't overwrite or impersonate another.
class PackStore(private val root: File) {
    // Written under a .tmp name and renamed when complete: a crash mid-install leaves nothing listed
    fun install(pack: Pack): InstalledPack {
        val localId = UUID.randomUUID().toString()
        val tmp = File(root, "$localId$TMP").apply { mkdirs() }
        File(tmp, MANIFEST).writeBytes(PackWriter.manifestBytes(pack.manifest, pack.files))
        pack.files.forEach { (name, bytes) -> File(tmp, name).writeBytes(bytes) }
        check(tmp.renameTo(File(root, localId))) { "Pack install failed" }
        return InstalledPack(localId, pack.manifest)
    }

    fun list(): List<InstalledPack> =
        root.listFiles().orEmpty()
            .filter { it.isDirectory && !it.name.endsWith(TMP) }
            .sortedBy { it.lastModified() }
            .mapNotNull { get(it.name) }

    fun get(localId: String): InstalledPack? {
        if (!LOCAL_ID.matches(localId)) return null
        val manifest = File(File(root, localId), MANIFEST).takeIf { it.isFile } ?: return null
        return runCatching { InstalledPack(localId, PackManifest.parse(manifest.readBytes())) }.getOrNull()
    }

    // Only image names a pack may hold, inside that pack's own directory
    fun file(localId: String, name: String): File? {
        if (!LOCAL_ID.matches(localId) || !IMAGE_NAME.matches(name)) return null
        return File(File(root, localId), name).takeIf { it.isFile }
    }

    // Writes an installed pack as a .doompet file
    fun export(localId: String, out: OutputStream) {
        val pack = get(localId) ?: error("No pack $localId")
        val files = pack.manifest.files.keys.associateWith { (file(localId, it) ?: error("Missing $it")).readBytes() }
        PackWriter.write(pack.manifest, files, out)
    }

    fun delete(localId: String) {
        if (LOCAL_ID.matches(localId)) File(root, localId).deleteRecursively()
    }

    private companion object {
        const val TMP = ".tmp"
        const val MANIFEST = "manifest.json"
        val LOCAL_ID = Regex("""[A-Za-z0-9-]{8,64}""")
        val IMAGE_NAME = Regex("""[a-z0-9_]{1,40}\.(png|webp)""")
    }
}
