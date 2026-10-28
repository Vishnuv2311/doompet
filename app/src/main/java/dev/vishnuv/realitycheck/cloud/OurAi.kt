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
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.ui.builder.ImageInbox
import dev.vishnuv.realitycheck.ui.builder.KitInput
import dev.vishnuv.realitycheck.ui.builder.Slot
import java.io.ByteArrayOutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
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
) {
    private val prefs = context.getSharedPreferences("our_ai", Context.MODE_PRIVATE)
    private val db get() = FirebaseFirestore.getInstance()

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
        const val PHOTO_PX = 1536
        const val MAX_RESULT_BYTES = 12L * 1024 * 1024
    }
}
