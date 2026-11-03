package dev.vishnuv.realitycheck.cloud

import dev.vishnuv.realitycheck.pack.Pack
import dev.vishnuv.realitycheck.pack.PackRead
import dev.vishnuv.realitycheck.pack.PackReader
import dev.vishnuv.realitycheck.pack.PackStore
import java.io.ByteArrayInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

interface KeyValues {
    operator fun get(key: String): Any?
    fun put(key: String, value: Any)
    fun remove(key: String)
    fun keys(): Set<String>
}

// Which job made which scene on this phone, which revision it has, and whether the user has seen how it ended.
// Only this phone's scenes can be fixed, so this is the proof of that. It stays when a scene is deleted, except the
// link: a job with a fetched revision and no link is a deleted scene, which must not come back. A remake that hadn't
// fetched anything has no revision to show for it, so deleting the scene marks each of its jobs as dropped.
class SceneLinks(private val values: KeyValues) {
    fun link(jobId: String) = values[LINK + jobId] as? String
    fun setLink(jobId: String, localId: String) = values.put(LINK + jobId, localId)
    fun fetchedRevision(jobId: String) = values[FETCHED + jobId] as? Int ?: 0

    fun recordFetch(jobId: String, localId: String, revision: Int) {
        setLink(jobId, localId)
        values.put(FETCHED + jobId, revision)
        values.remove(SEEN + jobId)
    }

    fun localIdFor(jobId: String) = link(jobId)?.takeIf { fetchedRevision(jobId) > 0 }

    // The job whose result this scene is. A whole remake still running is linked too, but hasn't delivered anything.
    fun jobFor(localId: String) = linksTo(localId).firstOrNull { fetchedRevision(it) > 0 }

    fun linksTo(localId: String) = values.keys().filter { it.startsWith(LINK) && values[it] == localId }.map { it.removePrefix(LINK) }
    fun unlink(jobId: String) = values.remove(LINK + jobId)

    // A whole remake still running for this scene: linked, but nothing fetched yet
    fun pendingRemake(localId: String) = linksTo(localId).firstOrNull { fetchedRevision(it) == 0 }

    // The user deleted the scene this job was for: whatever it delivers is not wanted
    fun drop(jobId: String) = values.put(DROPPED + jobId, true)
    fun isDropped(jobId: String) = values[DROPPED + jobId] == true

    // How a job ended stays on the builder until the user has been there and left
    fun isNews(jobId: String) = values[SEEN + jobId] != true
    fun markSeen(jobId: String) = values.put(SEEN + jobId, true)

    private companion object {
        const val LINK = "link:"
        const val FETCHED = "fetched:"
        const val SEEN = "seen:"
        const val DROPPED = "dropped:"
    }
}

// Puts a finished job's pack on the phone, once per revision. The screen and the worker can both fetch a job that
// just finished, and the download takes seconds, so everything that changes a scene's files waits its turn here.
class SceneInstaller(
    private val store: PackStore,
    private val links: SceneLinks,
    private val check: (Pack) -> Unit,
    private val onReplaced: suspend (localId: String, revision: Int) -> Unit,
    private val onUnlinked: (jobId: String) -> Unit,
) {
    private val lock = Mutex()

    fun planFor(job: SceneJob) = fetchPlan(job, links.fetchedRevision(job.id), links.link(job.id), links.isDropped(job.id))

    // Returns the scene's local id if this call changed it
    suspend fun fetch(jobId: String, read: suspend (String) -> SceneJob?, download: suspend (String) -> ByteArray): String? = lock.withLock {
        val job = read(jobId) ?: return null
        val plan = planFor(job)
        val path = job.packPath
        if (plan == FetchPlan.Skip || path == null) return null
        val bytes = download(path)
        withContext(Dispatchers.IO) {
            val parsed = PackReader.read(ByteArrayInputStream(bytes))
            val pack = (parsed as? PackRead.Ok)?.pack ?: error("Bad pack from the server: ${(parsed as PackRead.Rejected).reason}")
            check(pack)
            val installed = if (plan is FetchPlan.Replace) store.replace(plan.localId, pack) else store.install(pack)
            // A whole remake takes over: the job it replaced can no longer touch this scene
            links.linksTo(installed.localId).filter { it != jobId }.forEach(::unlink)
            links.recordFetch(jobId, installed.localId, job.revision)
            if (plan is FetchPlan.Replace) onReplaced(installed.localId, job.revision)
            installed.localId
        }
    }

    // The user deleted the scene: what's still running for it must not bring it back. The pack goes inside the lock
    // too, so a remake being started either links before this (and is dropped here) or finds the scene gone.
    suspend fun forget(localId: String) = lock.withLock {
        links.linksTo(localId).forEach(::drop)
        withContext(Dispatchers.IO) { store.delete(localId) }
    }

    // The account is gone: clears every link inside the lock, so a fetch mid-download can't record one afterwards
    suspend fun forgetAll(clear: () -> Unit) = lock.withLock { clear() }

    // A whole remake of this scene is starting, and its photo upload takes seconds. False: the scene is already
    // deleted, so the job is dropped and must not be started.
    suspend fun link(jobId: String, localId: String): Boolean = lock.withLock {
        val there = withContext(Dispatchers.IO) { store.get(localId) != null }
        if (there) links.setLink(jobId, localId) else drop(jobId)
        there
    }

    // False once the scene was deleted: its remake's job was dropped
    suspend fun stillWanted(jobId: String): Boolean = lock.withLock { !links.isDropped(jobId) }

    // The remake never started. Its photo stays, since a retry with the same job id doesn't upload it again.
    suspend fun unlinkStart(jobId: String) = lock.withLock { links.unlink(jobId) }

    private fun unlink(jobId: String) {
        links.unlink(jobId)
        onUnlinked(jobId)
    }

    private fun drop(jobId: String) {
        links.drop(jobId)
        unlink(jobId)
    }
}
