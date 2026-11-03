package dev.vishnuv.realitycheck.cloud

import dev.vishnuv.realitycheck.pack.PackFormatTest.Companion.webpVp8x
import dev.vishnuv.realitycheck.pack.PackManifest
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.pack.PackWriter
import dev.vishnuv.realitycheck.scene.frames.SceneFile
import dev.vishnuv.realitycheck.scene.frames.sceneJson
import dev.vishnuv.realitycheck.scene.frames.testScene
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneInstallerTest {
    private val store = PackStore(Files.createTempDirectory("packs").toFile())
    private val values = object : KeyValues {
        val map = HashMap<String, Any>()
        override fun get(key: String) = map[key]
        override fun put(key: String, value: Any) { map[key] = value }
        override fun remove(key: String) { map.remove(key) }
        override fun keys() = map.keys.toSet()
    }
    private val links = SceneLinks(values)
    private val replaced = ArrayList<Pair<String, Int>>()
    private val unlinked = ArrayList<String>()
    private val installer = SceneInstaller(
        store,
        links,
        check = {},
        onReplaced = { id, revision -> replaced += id to revision },
        onUnlinked = { unlinked += it },
    )

    private fun job(revision: Int = 1, id: String = "job") =
        SceneJob(id, "done", "", "CARTOON", 12, false, 12, 12, revision, "path", null, false, 0, null)

    private fun packBytes(revision: Int): ByteArray {
        val scene = testScene()
        val files = LinkedHashMap<String, ByteArray>()
        files["scene.json"] = sceneJson.encodeToString(SceneFile.serializer(), scene).encodeToByteArray()
        scene.frames.forEach { files[it] = webpVp8x(64, 64) }
        return ByteArrayOutputStream().also { PackWriter.write(PackManifest(id = "job-1234", revision = revision), files, it) }.toByteArray()
    }

    private suspend fun fetch(revision: Int, id: String = "job") =
        installer.fetch(id, read = { job(revision, id) }, download = { packBytes(revision) })

    @Test fun `a first result installs, and a second fetch does nothing`() = runBlocking {
        val localId = fetch(1)!!
        assertEquals(listOf(localId), store.list().map { it.localId })
        assertEquals(localId, links.localIdFor("job"))
        assertNull(fetch(1))
        assertEquals(1, store.list().size)
    }

    @Test fun `a redo replaces the same scene and says so`() = runBlocking {
        val localId = fetch(1)!!
        assertEquals(localId, fetch(2))
        assertEquals(2, store.get(localId)!!.manifest.revision)
        assertEquals(listOf(localId to 2), replaced)
    }

    @Test fun `a job that's gone changes nothing`() = runBlocking {
        assertNull(installer.fetch("job", read = { null }, download = { error("not asked for") }))
    }

    @Test fun `a whole remake takes over from the job it replaces`() = runBlocking {
        val localId = fetch(1, id = "old")!!
        links.setLink("new", localId)
        assertEquals(localId, fetch(1, id = "new"))
        assertEquals("new", links.jobFor(localId))
        assertEquals(listOf("old"), unlinked)
        // The old job's late redo can't touch the scene now
        assertNull(fetch(2, id = "old"))
    }

    @Test fun `a remake still running doesn't count as the scene's job`() = runBlocking {
        val localId = fetch(1, id = "old")!!
        links.setLink("new", localId)
        assertEquals("old", links.jobFor(localId))
    }

    // The download takes seconds, and the user can delete the scene during it
    @Test fun `deleting a scene during a redo's download keeps it deleted`() = runBlocking(Dispatchers.Default) {
        val localId = fetch(1)!!
        val downloading = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        val fetching = launch {
            installer.fetch("job", read = { job(2) }, download = {
                downloading.complete(Unit)
                finish.await()
                packBytes(2)
            })
        }
        downloading.await()
        val deleting = launch {
            installer.forget(localId)
            store.delete(localId)
        }
        delay(100)
        finish.complete(Unit)
        fetching.join()
        deleting.join()
        assertTrue(store.list().isEmpty())
        assertNull(fetch(2))
        assertTrue(store.list().isEmpty())
    }

    @Test fun `forgetting the account waits for a fetch in flight and leaves no link`() = runBlocking(Dispatchers.Default) {
        val downloading = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        val fetching = launch {
            installer.fetch("job", read = { job(1) }, download = {
                downloading.complete(Unit)
                finish.await()
                packBytes(1)
            })
        }
        downloading.await()
        var cleared = false
        val forgetting = launch { installer.forgetAll { values.map.clear(); cleared = true } }
        delay(100)
        assertFalse(cleared)
        finish.complete(Unit)
        fetching.join()
        forgetting.join()
        assertTrue(cleared)
        assertNull(links.link("job"))
        assertEquals(0, links.fetchedRevision("job"))
    }

    // The remake runs on the server while the user deletes the scene; its link goes, so only the drop remembers it
    @Test fun remakeOfDeletedSceneStaysAway() = runBlocking {
        val id = fetch(1, "old")!!
        links.setLink("remake", id)
        installer.forget(id)
        store.delete(id)
        assertNull(fetch(1, "remake"))
        assertTrue(store.list().isEmpty())
    }

    // The remake's photo upload takes seconds; the user deletes the scene before the job is linked
    @Test fun `a remake started for a scene deleted meanwhile is dropped`() = runBlocking {
        val id = fetch(1, "old")!!
        installer.forget(id)
        assertFalse(installer.link("remake", id))
        assertTrue(links.isDropped("remake"))
        assertNull(links.link("remake"))
        assertNull(fetch(1, "remake"))
        assertTrue(store.list().isEmpty())
    }

    // Linked first, then deleted during the upload, then the remake finishes
    @Test fun `a scene deleted during a remake's upload stays deleted`() = runBlocking {
        val id = fetch(1, "old")!!
        assertTrue(installer.link("remake", id))
        installer.forget(id)
        assertNull(fetch(1, "remake"))
        assertTrue(store.list().isEmpty())
    }

    @Test fun `a remake is still wanted until its scene is deleted`() = runBlocking {
        val id = fetch(1, "old")!!
        assertTrue(installer.link("remake", id))
        assertTrue(installer.stillWanted("remake"))
        installer.forget(id)
        assertFalse(installer.stillWanted("remake"))
    }

    @Test fun `a remake that failed to start leaves the scene alone`() = runBlocking {
        val id = fetch(1, "old")!!
        assertTrue(installer.link("remake", id))
        installer.unlinkStart("remake")
        assertNull(links.pendingRemake(id))
        assertFalse(links.isDropped("remake"))
        assertEquals("old", links.jobFor(id))
    }

    @Test fun `a running remake is found until the scene is deleted`() = runBlocking {
        val id = fetch(1, "old")!!
        links.setLink("remake", id)
        assertEquals("remake", links.pendingRemake(id))
        installer.forget(id)
        assertNull(links.pendingRemake(id))
        assertTrue(links.isDropped("remake"))
        assertTrue(links.isDropped("old"))
        assertEquals(listOf("old", "remake").sorted(), unlinked.sorted())
    }

    @Test fun `a scene with no remake running has none pending`() = runBlocking {
        val id = fetch(1, "old")!!
        assertNull(links.pendingRemake(id))
        assertFalse(links.isDropped("old"))
    }

    @Test fun `a finished scene is news until it's been seen`() = runBlocking {
        assertTrue(links.isNews("job"))
        links.markSeen("job")
        assertFalse(links.isNews("job"))
    }

    // Its notification opens the builder, which has to show it
    @Test fun `a redo arriving is news again`() = runBlocking {
        fetch(1)
        links.markSeen("job")
        fetch(2)
        assertTrue(links.isNews("job"))
    }
}
