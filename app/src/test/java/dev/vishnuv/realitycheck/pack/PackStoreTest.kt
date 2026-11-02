package dev.vishnuv.realitycheck.pack

import dev.vishnuv.realitycheck.pack.PackFormatTest.Companion.png
import dev.vishnuv.realitycheck.pack.PackFormatTest.Companion.webpVp8x
import dev.vishnuv.realitycheck.scene.frames.SceneFile
import dev.vishnuv.realitycheck.scene.frames.sceneJson
import dev.vishnuv.realitycheck.scene.frames.testScene
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PackStoreTest {
    private val root: File = Files.createTempDirectory("packs").toFile()
    private val store = PackStore(root)
    private val pack = Pack(
        PackManifest(
            id = "pack-1234abcd",
            name = "My car",
        ),
        mapOf("intact.png" to png(512, 512), "final.png" to png(512, 512), "stone.png" to png(64, 64)),
    )

    @Test fun `an installed pack is listed with its manifest`() {
        val installed = store.install(pack)
        assertEquals(listOf(installed.localId), store.list().map { it.localId })
        assertEquals("My car", store.list().single().manifest.name)
    }

    @Test fun `installed files can be read back`() {
        val installed = store.install(pack)
        assertArrayEquals(pack.files["final.png"], store.file(installed.localId, "final.png")!!.readBytes())
    }

    @Test fun `installing the same pack twice keeps both under different local ids`() {
        val a = store.install(pack)
        val b = store.install(pack)
        assertNotEquals(a.localId, b.localId)
        assertEquals(2, store.list().size)
    }

    @Test fun `a half-written install is never listed`() {
        File(root, "abandoned.tmp").mkdirs()
        assertTrue(store.list().isEmpty())
    }

    private val revised = Pack(
        pack.manifest.copy(revision = 2),
        mapOf("intact2.png" to png(256, 256), "final.png" to png(256, 256), "stone.png" to png(64, 64)),
    )

    @Test fun `replace keeps the local id and serves the new files`() {
        val installed = store.install(pack)
        val replaced = store.replace(installed.localId, revised)
        assertEquals(installed.localId, replaced.localId)
        assertEquals(2, store.get(installed.localId)!!.manifest.revision)
        assertArrayEquals(revised.files["intact2.png"], store.file(installed.localId, "intact2.png")!!.readBytes())
        assertEquals(listOf(installed.localId), store.list().map { it.localId })
    }

    @Test fun `replace removes files only the old pack had`() {
        val installed = store.install(pack)
        store.replace(installed.localId, revised)
        assertNull(store.file(installed.localId, "intact.png"))
    }

    @Test fun `a replace that crashed leaves the old pack listed`() {
        val installed = store.install(pack)
        File(root, "${installed.localId}.tmp").mkdirs()
        File(root, "${installed.localId}.old").mkdirs()
        assertEquals(listOf(1), store.list().map { it.manifest.revision })
    }

    @Test fun `a replace that crashed between its two renames brings the old pack back`() {
        val installed = store.install(pack)
        File(root, installed.localId).renameTo(File(root, "${installed.localId}.old"))
        assertEquals(listOf(installed.localId), store.list().map { it.localId })
        assertArrayEquals(pack.files["final.png"], store.file(installed.localId, "final.png")!!.readBytes())
    }

    @Test fun `replace of a missing pack installs under that id`() {
        val replaced = store.replace("missing-1234", revised)
        assertEquals("missing-1234", replaced.localId)
        assertEquals(2, store.get("missing-1234")!!.manifest.revision)
    }

    @Test fun `list skips a stage-still pack left from an older build`() {
        val old = File(root, "older-1234").apply { mkdirs() }
        File(old, "manifest.json").writeText("""{"format":"doompet","schema":1,"id":"pack-1234abcd","name":"Old"}""")
        assertTrue(store.list().isEmpty())
        assertTrue(old.exists())
    }

    @Test fun `deleting removes the pack and its files`() {
        val installed = store.install(pack)
        store.delete(installed.localId)
        assertTrue(store.list().isEmpty())
        assertFalse(File(root, installed.localId).exists())
    }

    @Test fun `file lookups can't escape the pack`() {
        val installed = store.install(pack)
        assertNull(store.file(installed.localId, "../${installed.localId}/final.png"))
        assertNull(store.file("../x", "final.png"))
        assertNull(store.file(installed.localId, "manifest.json"))
    }

    @Test fun `an exported pack reads back as the same pack`() {
        val installed = store.install(framePack)
        val out = java.io.ByteArrayOutputStream().also { store.export(installed.localId, it) }.toByteArray()
        val read = (PackReader.read(java.io.ByteArrayInputStream(out)) as PackRead.Ok).pack
        assertEquals(framePack.scene, read.scene)
        assertEquals(framePack.files.keys, read.files.keys)
    }

    private val framePack: Pack get() = framePack()

    private fun framePack(scene: SceneFile = testScene().copy(frames = testScene().frames.dropLast(1) + "f-011.webp")): Pack {
        val files = scene.frames.associateWith { webpVp8x(256, 256) } +
            (SCENE_FILE to sceneJson.encodeToString(SceneFile.serializer(), scene).encodeToByteArray())
        val manifest = PackManifest(schema = PackManifest.SCHEMA_FRAMES, id = "pack-1234abcd")
        val out = java.io.ByteArrayOutputStream().also { PackWriter.write(manifest, files, it) }.toByteArray()
        return (PackReader.read(java.io.ByteArrayInputStream(out)) as PackRead.Ok).pack
    }

    @Test fun `an installed frame pack lists with its scene's name and reads its scene back`() {
        val installed = store.install(framePack)
        assertEquals("Test", store.list().single().manifest.name)
        assertEquals(PackManifest.SCHEMA_FRAMES, store.list().single().manifest.schema)
        assertEquals(framePack.scene, store.scene(installed.localId))
    }

    @Test fun `a frame name with a hyphen can be read back`() {
        val installed = store.install(framePack)
        assertArrayEquals(framePack.files["f-011.webp"], store.file(installed.localId, "f-011.webp")!!.readBytes())
    }

    @Test fun `an exported frame pack reads back byte for byte`() {
        val first = framePack
        val out = java.io.ByteArrayOutputStream()
        store.export(store.install(first).localId, out)
        val again = (PackReader.read(java.io.ByteArrayInputStream(out.toByteArray())) as PackRead.Ok).pack
        assertEquals(first.files.keys, again.files.keys)
        first.files.forEach { (name, bytes) -> assertArrayEquals(name, bytes, again.files[name]) }
        assertEquals(first.manifest.id, again.manifest.id)
        assertEquals(first.manifest.revision, again.manifest.revision)
        assertEquals(first.scene, again.scene)
    }

    @Test fun `a Tamil name survives install and export`() {
        val installed = store.install(framePack(testScene().copy(name = "நாய் 🐶")))
        assertEquals("நாய் 🐶", store.get(installed.localId)?.manifest?.name)
        val out = java.io.ByteArrayOutputStream()
        store.export(installed.localId, out)
        assertEquals("நாய் 🐶", (PackReader.read(java.io.ByteArrayInputStream(out.toByteArray())) as PackRead.Ok).pack.manifest.name)
    }

    @Test fun `a missing or broken scene json gives no scene`() {
        val installed = store.install(framePack)
        val file = File(File(root, installed.localId), SCENE_FILE)
        file.writeText("{")
        assertNull(store.scene(installed.localId))
        file.writeText("""{"format":2}""")
        assertNull(store.scene(installed.localId))
        file.delete()
        assertNull(store.scene(installed.localId))
    }

    @Test fun `a stage-still pack has no scene`() {
        assertNull(store.scene(store.install(pack).localId))
    }

    @Test fun `no scene for a local id outside the store`() {
        assertNull(store.scene("../x"))
    }

    @Test fun `a pack with an installed pack's id keeps both`() {
        val first = store.install(framePack)
        val before = store.file(first.localId, SCENE_FILE)!!.readBytes()
        val second = store.install(framePack(testScene().copy(name = "Another")))
        assertNotEquals(first.localId, second.localId)
        assertEquals(2, store.list().size)
        assertArrayEquals(before, store.file(first.localId, SCENE_FILE)!!.readBytes())
    }

    @Test fun `the manifest still can't be read as a pack file`() {
        assertNull(store.file(store.install(framePack).localId, "manifest.json"))
    }

    @Test fun `get finds a pack by local id`() {
        val installed = store.install(pack)
        assertEquals("My car", store.get(installed.localId)?.manifest?.name)
        assertNull(store.get("missing-00000000"))
    }
}
