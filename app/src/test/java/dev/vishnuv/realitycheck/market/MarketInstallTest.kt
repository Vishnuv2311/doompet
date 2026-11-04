package dev.vishnuv.realitycheck.market

import dev.vishnuv.realitycheck.pack.Pack
import dev.vishnuv.realitycheck.pack.PackFormatTest.Companion.webpVp8x
import dev.vishnuv.realitycheck.pack.PackManifest
import dev.vishnuv.realitycheck.pack.PackRead
import dev.vishnuv.realitycheck.pack.PackReader
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.pack.PackWriter
import dev.vishnuv.realitycheck.pack.SCENE_FILE
import dev.vishnuv.realitycheck.scene.frames.SceneFile
import dev.vishnuv.realitycheck.scene.frames.sceneJson
import dev.vishnuv.realitycheck.scene.frames.testScene
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

// A market pack that passes PackReader but whose frames won't decode must not stay installed
class MarketInstallTest {
    private val store = PackStore(Files.createTempDirectory("market-install").toFile())

    private fun pack(): Pack {
        val scene = testScene().let { it.copy(frames = it.frames.dropLast(1) + "f-011.webp") }
        val files = scene.frames.associateWith { webpVp8x(256, 256) } +
            (SCENE_FILE to sceneJson.encodeToString(SceneFile.serializer(), scene).encodeToByteArray())
        val manifest = PackManifest(schema = PackManifest.SCHEMA_FRAMES, id = "pack-1234abcd")
        val out = ByteArrayOutputStream().also { PackWriter.write(manifest, files, it) }.toByteArray()
        return (PackReader.read(ByteArrayInputStream(out)) as PackRead.Ok).pack
    }

    @Test fun `a pack that plays is installed and its id returned`() {
        val localId = installChecked(store, pack()) { store.get(it) != null }
        assertNotNull(store.get(localId))
        assertEquals(1, store.list().size)
    }

    @Test fun `a pack that won't play is deleted again and rejected`() {
        try {
            installChecked(store, pack()) { false }
            fail("expected PackRejected")
        } catch (e: PackRejected) {
            // Nothing of it stays on the phone
            assertTrue(store.list().isEmpty())
        }
    }

    @Test fun `a check that throws counts as not playing`() {
        var asked: String? = null
        try {
            installChecked(store, pack()) {
                asked = it
                error("decoder blew up")
            }
            fail("expected PackRejected")
        } catch (e: PackRejected) {
            assertNull(store.get(asked!!))
            assertTrue(store.list().isEmpty())
        }
    }

    @Test fun `an install nobody stopped is kept and its id returned`() = runBlocking {
        val localId = installUnlessStopped(store) { store.install(pack()).localId }
        assertNotNull(store.get(localId))
        assertEquals(1, store.list().size)
    }

    @Test fun `a caller stopped while the install ran leaves no copy behind`() = runBlocking {
        var installed: String? = null
        val job = launch {
            val me = coroutineContext.job
            installUnlessStopped(store) {
                // The page closes while the pack is going in
                me.cancel()
                store.install(pack()).localId.also { installed = it }
            }
            fail("a stopped caller must not get the id")
        }
        job.join()
        assertTrue(job.isCancelled)
        // The install ran to its end, then the copy was deleted, since no one holds its id
        assertNotNull(installed)
        assertTrue(store.list().isEmpty())
    }

    @Test fun `a cancelled check leaves nothing installed and stays a cancellation`() {
        try {
            installChecked(store, pack()) { throw CancellationException("stop") }
            fail("expected CancellationException")
        } catch (e: CancellationException) {
            assertTrue(store.list().isEmpty())
        }
    }
}
