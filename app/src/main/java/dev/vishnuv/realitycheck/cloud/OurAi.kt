package dev.vishnuv.realitycheck.cloud

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.functions.HttpsCallableOptions
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageMetadata
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.data.SettingsRepository
import dev.vishnuv.realitycheck.market.MarketLinks
import dev.vishnuv.realitycheck.overlay.SceneArt
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.pack.previews
import dev.vishnuv.realitycheck.scene.SceneRef
import java.io.ByteArrayOutputStream
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import dev.vishnuv.realitycheck.stats.StatEvent
import dev.vishnuv.realitycheck.stats.Stats

// Our AI from the app's side: uploads the photo, starts jobs and redos at the price the user saw, follows them, and
// installs each finished pack. Which job made which scene is kept here, since only this phone's scenes can be fixed.
@Singleton
class OurAi @Inject constructor(
    @ApplicationContext private val context: Context,
    private val account: Account,
    private val store: PackStore,
    private val settings: SettingsRepository,
    private val marketLinks: MarketLinks,
) {
    private val prefs = context.getSharedPreferences("our_ai", Context.MODE_PRIVATE)
    private val db get() = FirebaseFirestore.getInstance()
    private val functions get() = FirebaseFunctions.getInstance()
    private val photos = File(context.noBackupFilesDir, PHOTO_DIR)
    private val links = SceneLinks(object : KeyValues {
        override fun get(key: String) = prefs.all[key]
        override fun put(key: String, value: Any) = prefs.edit().apply {
            when (value) {
                is Boolean -> putBoolean(key, value)
                is Int -> putInt(key, value)
                else -> putString(key, value.toString())
            }
        }.apply()
        override fun remove(key: String) = prefs.edit().remove(key).apply()
        override fun keys() = prefs.all.keys.toSet()
    })
    private val installer = SceneInstaller(
        store,
        links,
        check = { pack ->
            val broken = previews(pack) { frame -> runCatching { SceneArt.decodeBytes(frame, CHECK_PX).recycle() }.getOrNull() }.broken
            check(broken == null) { "A frame won't open: $broken" }
        },
        // A whole remake has different frames from the scene it replaced; a redo has the same ones
        onReplaced = { localId, revision -> settings.sceneReplaced(SceneRef.Installed(localId), clearFramesShown = revision == 1) },
        onUnlinked = { jobId -> photoFile(jobId).delete() },
    )

    suspend fun options(): OurAiOptions =
        parseOurAiOptions(functions.getHttpsCallable("ourAiOptions").call().await().getData() as Map<*, *>)

    // The credit price for a frame count; the server is the only one who knows the rate. jobId: the scene a redo
    // belongs to, whose price depends on it.
    suspend fun quote(frames: Int, redo: Boolean, ultra: Boolean = false, jobId: String? = null): Int {
        val request = buildMap {
            put("frames", frames)
            put("redo", redo)
            put("ultra", ultra)
            if (jobId != null) put("jobId", jobId)
        }
        val result = functions.getHttpsCallable("sceneQuote").call(request).await()
        return ((result.getData() as Map<*, *>)["credits"] as Number).toInt()
    }

    // credits: the price the user saw. replacing: the scene the result takes over, for a whole remake. Safe to call
    // again with the same job id: the photo goes up once and the server finds the job it already started.
    // listingId: a market listing whose idea and style the server uses instead of the description and style
    suspend fun startScene(jobId: String, description: String, style: String, frames: Int, credits: Int, ultra: Boolean, photo: Uri?, replacing: String?, listingId: String? = null) {
        val uid = account.uid ?: error("Sign in first")
        // Linked before the upload, which takes seconds: deleting the scene meanwhile has to find this remake
        if (replacing != null && !installer.link(jobId, replacing)) throw SceneDeletedException()
        try {
            if (photo != null) {
                uploadOnce(
                    uploaded = prefs.getBoolean(UPLOADED + jobId, false),
                    refused = { (it as? StorageException)?.errorCode == StorageException.ERROR_NOT_AUTHORIZED },
                    mark = { prefs.edit().putBoolean(UPLOADED + jobId, true).apply() },
                ) {
                    val bytes = withContext(Dispatchers.Default) { photoBytes(photo) }
                    withContext(Dispatchers.IO) { photos.mkdirs(); photoFile(jobId).writeBytes(bytes) }
                    FirebaseStorage.getInstance().reference.child("uploads/$uid/$jobId")
                        .putBytes(bytes, StorageMetadata.Builder().setContentType("image/jpeg").build()).await()
                }
            }
            // Deleted during the upload: stop before the server charges for a result nobody wants
            if (replacing != null && !installer.stillWanted(jobId)) throw SceneDeletedException()
        } catch (e: Throwable) {
            // Nothing was started, so nothing may later replace the scene
            if (replacing != null) withContext(NonCancellable) { installer.unlinkStart(jobId) }
            throw e
        }
        try {
            functions.getHttpsCallable("startSceneJob").call(
                mapOf("jobId" to jobId, "description" to description, "style" to style, "frames" to frames, "hasPhoto" to (photo != null), "credits" to credits, "ultra" to ultra) +
                    listOfNotNull(listingId?.let { "listingId" to it }),
            ).await()
        } catch (e: FirebaseFunctionsException) {
            // Only a refusal ends the link; a lost reply or a cut-off call may have started (and charged) the job
            if (replacing != null && startRefused(e.code.name)) withContext(NonCancellable) { installer.unlinkStart(jobId) }
            throw e
        }
        prefs.edit().putString(LAST_SCENE, jobId).remove(UPLOADED + jobId).apply()
        Stats.log(StatEvent.SceneJobStarted(frames, ultra, photo != null, fromListing = listingId != null, remake = replacing != null, free = credits == 0))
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
        Stats.log(StatEvent.RedoStarted(frames.size))
    }

    // localId: a scene this phone made; only those offer the flag
    suspend fun reportScene(localId: String, reason: ReportReason) {
        val jobId = jobFor(localId) ?: error("This scene has no job")
        functions.getHttpsCallable("reportScene", ONE_USE_TOKEN).call(mapOf("jobId" to jobId, "reason" to reason.wire)).await()
    }

    // The most recent scene this phone started, to show its progress again after the app was closed
    // (null when the user deleted that scene, so the builder doesn't show a job they threw away)
    val lastSceneId: String? get() = prefs.getString(LAST_SCENE, null)?.takeUnless(links::isDropped)

    fun sceneJob(id: String): Flow<SceneJob?> =
        db.collection(SCENE_JOBS).document(id).snapshots().map(::sceneJobOf).catch { emit(null) }

    // A document this account can't read counts as no job
    suspend fun sceneJobNow(id: String): SceneJob? = runCatching { sceneJobOf(db.collection(SCENE_JOBS).document(id).get().await()) }.getOrNull()

    private fun sceneJobOf(doc: DocumentSnapshot): SceneJob? {
        val data = doc.data ?: return null
        return parseSceneJob(doc.id, data + ("createdAt" to doc.getTimestamp("createdAt")?.toDate()?.time))
    }

    // Puts a finished job's pack on the phone, once per revision. Returns the scene's local id if this call changed it.
    suspend fun fetchScene(jobId: String): String? = installer.fetch(
        jobId,
        read = { id -> sceneJobOf(db.collection(SCENE_JOBS).document(id).get().await()) },
        download = { path ->
            if (!packPathOk(path, account.uid, jobId)) error("Not this job's pack")
            FirebaseStorage.getInstance().reference.child(path).getBytes(MAX_PACK_BYTES).await()
        },
    )?.also { prefs.edit().putString(LAST_SCENE, jobId).apply(); Stats.log(StatEvent.SceneReady) }
        // A Make it mine job's credit moves to its scene once the scene is on the phone
        .also { links.localIdFor(jobId)?.let { localId -> marketLinks.moveJobSource(jobId, localId) } }

    fun needsFetch(job: SceneJob): FetchPlan = installer.planFor(job)

    // Finished scenes or redos this phone hasn't got yet (a push can be missed)
    suspend fun unfetchedScenes(): List<String> {
        val uid = account.uid ?: return emptyList()
        val done = db.collection(SCENE_JOBS).whereEqualTo("uid", uid).whereEqualTo("status", "done").get().await()
        return done.documents.mapNotNull(::sceneJobOf).filter { installer.planFor(it) != FetchPlan.Skip }.map { it.id }
    }

    fun localIdFor(jobId: String): String? = links.localIdFor(jobId)

    fun jobFor(localId: String): String? = links.jobFor(localId)

    // The job of a whole remake still running for this scene, if any: deleting the scene loses it too
    fun remakeFor(localId: String): String? = links.pendingRemake(localId)

    // The scene was deleted: its market links (listing, submission, credit) go with it
    suspend fun forget(localId: String) {
        installer.forget(localId)
        withContext(Dispatchers.IO) { marketLinks.forget(localId) }
    }

    fun keptPhoto(jobId: String): File? = photoFile(jobId).takeIf { it.isFile }

    // How this job ended still needs showing on the builder
    fun isNews(jobId: String): Boolean = links.isNews(jobId)

    fun markSeen(jobId: String) = links.markSeen(jobId)

    // After the account is deleted: its jobs are gone from the server, so nothing here can be fixed, remade or fetched
    // from them. Drops the job-to-scene links, fetched revisions, seen marks, the last scene and upload marks, and the
    // kept photos. The installed scenes stay in PackStore. Waits for a fetch in flight; call it off the main thread.
    suspend fun forgetAccount() {
        installer.forgetAll { prefs.edit().clear().apply() }
        photos.deleteRecursively()
    }

    private fun photoFile(jobId: String) = File(photos, "$jobId.jpg")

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
        const val SCENE_JOBS = "sceneJobs"
        const val LAST_SCENE = "last_scene"
        const val UPLOADED = "uploaded:"
        const val PHOTO_DIR = "scene_photos"
        // Just over the pack cap
        const val MAX_PACK_BYTES = 33L * 1024 * 1024
        const val CHECK_PX = 96
        const val PHOTO_PX = 1536
    }
}

// Reports work signed out, so the server spends each App Check token on one report (consumeAppCheckToken in
// functions/src/index.ts): a token copied from a real phone can't send more. Only reportScene, reportListing and
// sendFeedback (Talk to DoomPet, which also works signed out).
internal val ONE_USE_TOKEN: HttpsCallableOptions = HttpsCallableOptions.Builder().setLimitedUseAppCheckTokens(true).build()
