package dev.vishnuv.realitycheck.cloud

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.firestore.DocumentSnapshot
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.data.SettingsRepository
import dev.vishnuv.realitycheck.overlay.SceneArt
import dev.vishnuv.realitycheck.pack.PackRead
import dev.vishnuv.realitycheck.pack.PackReader
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.pack.previews
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.ui.builder.ImageInbox
import dev.vishnuv.realitycheck.ui.builder.KitInput
import dev.vishnuv.realitycheck.ui.builder.Slot
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

// An Our AI job as the app sees it
// refunded: it failed before anything billable was made, so the credit went back
data class Job(val id: String, val status: String, val error: String?, val refunded: Boolean = false) {
    val running: Boolean get() = status == "queued" || status == "running"
}

// Our AI from the app's side: uploads the photo, starts the job (the server takes one credit), follows it,
// and copies the made images into the builder's tray. The server builds the prompts from the kit fields.
@Singleton
class OurAi @Inject constructor(
    @ApplicationContext private val context: Context,
    private val account: Account,
    private val inbox: ImageInbox,
    private val store: PackStore,
    private val settings: SettingsRepository,
) {
    private val prefs = context.getSharedPreferences("our_ai", Context.MODE_PRIVATE)
    private val db get() = FirebaseFirestore.getInstance()
    private val functions get() = FirebaseFunctions.getInstance()
    // The screen and the worker can both fetch a job that just finished
    private val fetching = Mutex()
    private val photos = File(context.noBackupFilesDir, PHOTO_DIR)

    // The credit price for a frame count; the server is the only one who knows the rate
    suspend fun quote(frames: Int, redo: Boolean): Int {
        val result = functions.getHttpsCallable("sceneQuote").call(mapOf("frames" to frames, "redo" to redo)).await()
        return ((result.getData() as Map<*, *>)["credits"] as Number).toInt()
    }

    // credits: the price the user saw. replacing: the scene the result takes over, for a whole remake. Safe to call
    // again with the same job id: the photo goes up once and the server finds the job it already started.
    suspend fun startScene(jobId: String, description: String, style: String, frames: Int, credits: Int, photo: Uri?, replacing: String?) {
        val uid = account.uid ?: error("Sign in first")
        if (photo != null && !prefs.getBoolean(UPLOADED + jobId, false)) {
            val bytes = withContext(Dispatchers.Default) { photoBytes(photo) }
            withContext(Dispatchers.IO) { photos.mkdirs(); photoFile(jobId).writeBytes(bytes) }
            FirebaseStorage.getInstance().reference.child("uploads/$uid/$jobId")
                .putBytes(bytes, StorageMetadata.Builder().setContentType("image/jpeg").build()).await()
            prefs.edit().putBoolean(UPLOADED + jobId, true).apply()
        }
        if (replacing != null) prefs.edit().putString(LINK + jobId, replacing).apply()
        functions.getHttpsCallable("startSceneJob").call(
            mapOf("jobId" to jobId, "description" to description, "style" to style, "frames" to frames, "hasPhoto" to (photo != null), "credits" to credits),
        ).await()
        prefs.edit().putString(LAST_SCENE, jobId).remove(UPLOADED + jobId).apply()
    }

    suspend fun startRedo(jobId: String, redoId: String, frames: List<Int>, note: String?, credits: Int) {
        val request = buildMap {
            put("jobId", jobId)
            put("redoId", redoId)
            put("frames", frames)
            put("credits", credits)
            if (!note.isNullOrBlank()) put("note", note)
        }
        functions.getHttpsCallable("startRedo").call(request).await()
    }

    // The most recent scene this phone started, to show its progress again after the app was closed
    val lastSceneId: String? get() = prefs.getString(LAST_SCENE, null)

    fun sceneJob(id: String): Flow<SceneJob?> =
        db.collection(SCENE_JOBS).document(id).snapshots().map(::sceneJobOf).catch { emit(null) }

    // A document this account can't read counts as no job
    suspend fun sceneJobNow(id: String): SceneJob? = runCatching { sceneJobOf(db.collection(SCENE_JOBS).document(id).get().await()) }.getOrNull()

    private fun sceneJobOf(doc: DocumentSnapshot): SceneJob? {
        val data = doc.data ?: return null
        return parseSceneJob(doc.id, data + ("createdAt" to doc.getTimestamp("createdAt")?.toDate()?.time))
    }

    // Puts a finished job's pack on the phone, once per revision. Returns the scene's local id if this call changed it.
    suspend fun fetchScene(jobId: String): String? = fetching.withLock {
        val doc = db.collection(SCENE_JOBS).document(jobId).get().await()
        val job = sceneJobOf(doc) ?: return null
        val plan = fetchPlan(job, prefs.getInt(FETCHED_REVISION + jobId, 0), prefs.getString(LINK + jobId, null))
        if (plan == FetchPlan.Skip) return null
        val path = job.packPath ?: return null
        val bytes = FirebaseStorage.getInstance().reference.child(path).getBytes(MAX_PACK_BYTES).await()
        withContext(Dispatchers.IO) {
            val read = PackReader.read(ByteArrayInputStream(bytes))
            val pack = (read as? PackRead.Ok)?.pack ?: error("Bad pack from the server: ${(read as PackRead.Rejected).reason}")
            val broken = previews(pack) { frame -> runCatching { SceneArt.decodeBytes(frame, CHECK_PX).recycle() }.getOrNull() }.broken
            check(broken == null) { "A frame won't open: $broken" }
            val installed = if (plan is FetchPlan.Replace) store.replace(plan.localId, pack) else store.install(pack)
            // A whole remake takes over: the job it replaced can no longer touch this scene
            linksTo(installed.localId).filter { it != jobId }.forEach(::unlink)
            prefs.edit().putString(LINK + jobId, installed.localId).putInt(FETCHED_REVISION + jobId, job.revision).apply()
            if (plan is FetchPlan.Replace) settings.sceneReplaced(SceneRef.Installed(installed.localId), clearFramesShown = job.revision == 1)
            installed.localId
        }
    }

    // Finished scenes or redos this phone hasn't got yet (a push can be missed)
    suspend fun unfetchedScenes(): List<String> {
        val uid = account.uid ?: return emptyList()
        val done = db.collection(SCENE_JOBS).whereEqualTo("uid", uid).whereEqualTo("status", "done").get().await()
        return done.documents.mapNotNull(::sceneJobOf)
            .filter { fetchPlan(it, prefs.getInt(FETCHED_REVISION + it.id, 0), prefs.getString(LINK + it.id, null)) != FetchPlan.Skip }
            .map { it.id }
    }

    fun localIdFor(jobId: String): String? = prefs.getString(LINK + jobId, null)?.takeIf { prefs.getInt(FETCHED_REVISION + jobId, 0) > 0 }

    // The job whose result this scene is. A whole remake still running is linked too, but hasn't delivered anything.
    fun jobFor(localId: String): String? = linksTo(localId).firstOrNull { prefs.getInt(FETCHED_REVISION + it, 0) > 0 }

    // The user deleted the scene: what's still running for it must not bring it back
    fun forget(localId: String) = linksTo(localId).forEach(::unlink)

    fun keptPhoto(jobId: String): File? = photoFile(jobId).takeIf { it.isFile }

    private fun linksTo(localId: String): List<String> =
        prefs.all.filter { (key, value) -> key.startsWith(LINK) && value == localId }.keys.map { it.removePrefix(LINK) }

    private fun unlink(jobId: String) {
        prefs.edit().remove(LINK + jobId).apply()
        photoFile(jobId).delete()
    }

    private fun photoFile(jobId: String) = File(photos, "$jobId.jpg")

    // Returns the new job's id
    suspend fun start(kit: KitInput, photo: Uri): String {
        val uid = account.uid ?: error("Sign in first")
        // The job id is ours, so a retry finds the same job on the server instead of paying again
        val jobId = UUID.randomUUID().toString()
        val bytes = withContext(Dispatchers.Default) { photoBytes(photo) }
        FirebaseStorage.getInstance().reference.child("uploads/$uid/$jobId")
            .putBytes(bytes, StorageMetadata.Builder().setContentType("image/jpeg").build()).await()
        FirebaseFunctions.getInstance().getHttpsCallable("startJob").call(
            mapOf(
                "jobId" to jobId,
                "kit" to mapOf(
                    "subject" to kit.subject.trim(),
                    "thrown" to kit.thrown.trim(),
                    "style" to kit.style.name,
                    "middles" to kit.middles,
                    "blinks" to kit.blinks,
                    "life" to kit.life.value,
                    "alongPath" to kit.alongPath,
                ),
            ),
        ).await()
        prefs.edit().putString(LAST_JOB, jobId).apply()
        return jobId
    }

    // The most recent job this phone started, to show its progress again after the app was closed
    val lastJobId: String? get() = prefs.getString(LAST_JOB, null)

    fun job(id: String): Flow<Job?> = db.collection("jobs").document(id).snapshots().map { doc ->
        if (!doc.exists()) null
        else Job(doc.id, doc.getString("status") ?: "queued", doc.getString("error"), doc.getBoolean("refunded") == true)
    }.catch { emit(null) }

    // Copies a finished job's images into the tray, once per job. Returns how many arrived.
    suspend fun fetch(jobId: String): Int {
        if (jobId in fetched()) return 0
        val doc = db.collection("jobs").document(jobId).get().await()
        if (doc.getString("status") != "done") return 0
        @Suppress("UNCHECKED_CAST")
        val outputs = doc.get("outputs") as? Map<String, String> ?: return 0
        val storage = FirebaseStorage.getInstance()
        var count = 0
        for (slot in Slot.entries) {
            val path = outputs[slot.name] ?: continue
            val bytes = storage.reference.child(path).getBytes(MAX_RESULT_BYTES).await()
            inbox.addMade(slot, bytes)
            count++
        }
        prefs.edit().putStringSet(FETCHED, fetched() + jobId).apply()
        return count
    }

    // Finished jobs whose images this phone hasn't copied yet (a push can be missed)
    suspend fun unfetchedDone(): List<String> {
        val uid = account.uid ?: return emptyList()
        val done = db.collection("jobs").whereEqualTo("uid", uid).whereEqualTo("status", "done").get().await()
        return done.documents.map { it.id } - fetched()
    }

    private fun fetched(): Set<String> = prefs.getStringSet(FETCHED, emptySet()).orEmpty()

    // The photo downscaled and re-encoded, which also drops its metadata (location, camera)
    private fun photoBytes(uri: Uri): ByteArray {
        val bitmap = if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                val scale = minOf(1f, PHOTO_PX.toFloat() / maxOf(info.size.width, info.size.height))
                decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            @Suppress("DEPRECATION")
            MediaStore.Images.Media.getBitmap(context.contentResolver, uri).let {
                val scale = minOf(1f, PHOTO_PX.toFloat() / maxOf(it.width, it.height))
                Bitmap.createScaledBitmap(it, (it.width * scale).toInt().coerceAtLeast(1), (it.height * scale).toInt().coerceAtLeast(1), true)
            }
        }
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
            .also { bitmap.recycle() }
    }

    private companion object {
        const val LAST_JOB = "last_job"
        const val FETCHED = "fetched"
        const val SCENE_JOBS = "sceneJobs"
        const val LAST_SCENE = "last_scene"
        const val LINK = "link:"
        const val FETCHED_REVISION = "fetched:"
        const val UPLOADED = "uploaded:"
        const val PHOTO_DIR = "scene_photos"
        // Just over the pack cap
        const val MAX_PACK_BYTES = 33L * 1024 * 1024
        const val CHECK_PX = 96
        const val PHOTO_PX = 1536
        const val MAX_RESULT_BYTES = 12L * 1024 * 1024
    }
}
