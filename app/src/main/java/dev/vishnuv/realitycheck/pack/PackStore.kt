package dev.vishnuv.realitycheck.pack

import dev.vishnuv.realitycheck.scene.frames.ParsedScene
import dev.vishnuv.realitycheck.scene.frames.SceneFile
import dev.vishnuv.realitycheck.scene.frames.parseScene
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
        check(written(localId, pack).renameTo(File(root, localId))) { "Pack install failed" }
        return InstalledPack(localId, pack.manifest)
    }

    // A new revision under the same local id, so the scene stays picked. The old files stay until the new ones are
    // complete, and list() puts them back if a crash came between the two renames.
    fun replace(localId: String, pack: Pack): InstalledPack {
        val tmp = written(localId, pack)
        val live = File(root, localId)
        val old = File(root, "$localId$OLD").apply { deleteRecursively() }
        if (live.exists()) check(live.renameTo(old)) { "Pack replace failed" }
        check(tmp.renameTo(live)) { "Pack replace failed" }
        old.deleteRecursively()
        return InstalledPack(localId, pack.manifest)
    }

    private fun written(localId: String, pack: Pack): File {
        val tmp = File(root, "$localId$TMP").apply { deleteRecursively(); mkdirs() }
        File(tmp, MANIFEST).writeBytes(PackWriter.manifestBytes(pack.manifest, pack.files))
        pack.files.forEach { (name, bytes) -> File(tmp, name).writeBytes(bytes) }
        return tmp
    }

    fun list(): List<InstalledPack> {
        root.listFiles().orEmpty().filter { it.isDirectory && it.name.endsWith(OLD) }.forEach { old ->
            val live = File(root, old.name.removeSuffix(OLD))
            if (live.exists()) old.deleteRecursively() else old.renameTo(live)
        }
        return root.listFiles().orEmpty()
            .filter { it.isDirectory && !it.name.endsWith(TMP) }
            .sortedBy { it.lastModified() }
            .mapNotNull { get(it.name) }
    }

    fun get(localId: String): InstalledPack? {
        if (!LOCAL_ID.matches(localId)) return null
        val manifest = File(File(root, localId), MANIFEST).takeIf { it.isFile } ?: return null
        // A stage-still pack from an older build isn't a scene any more; its folder is left alone
        return runCatching { InstalledPack(localId, PackManifest.parse(manifest.readBytes())) }.getOrNull()
            ?.takeIf { it.manifest.schema == PackManifest.SCHEMA_FRAMES }
    }

    // Only names a pack may hold, inside that pack's own directory
    fun file(localId: String, name: String): File? {
        if (!LOCAL_ID.matches(localId) || (name != SCENE_FILE && !FILE_NAME.matches(name))) return null
        return File(File(root, localId), name).takeIf { it.isFile }
    }

    // An installed frame pack's scene; null when it has none, or it has gone missing or bad since it was read
    fun scene(localId: String): SceneFile? = runCatching {
        file(localId, SCENE_FILE)?.let { (parseScene(it.readText()) as? ParsedScene.Ok)?.scene }
    }.getOrNull()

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
        const val OLD = ".old"
        const val MANIFEST = "manifest.json"
        val LOCAL_ID = Regex("""[A-Za-z0-9-]{8,64}""")
    }
}
