package dev.vishnuv.realitycheck.pack

import dev.vishnuv.realitycheck.pack.PackFormatTest.Companion.png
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
            stages = listOf("intact.png", "final.png"),
            projectile = ProjectileSpec(image = "stone.png"),
            hitRegion = listOf(0.1f, 0.4f, 0.9f, 0.8f),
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
        val installed = store.install(pack)
        val out = java.io.ByteArrayOutputStream()
        store.export(installed.localId, out)
        val read = PackReader.read(java.io.ByteArrayInputStream(out.toByteArray())) as PackRead.Ok
        assertEquals("My car", read.pack.manifest.name)
        pack.files.forEach { (name, bytes) -> assertArrayEquals(bytes, read.pack.files[name]) }
    }

    @Test fun `get finds a pack by local id`() {
        val installed = store.install(pack)
        assertEquals("My car", store.get(installed.localId)?.manifest?.name)
        assertNull(store.get("missing-00000000"))
    }
}
