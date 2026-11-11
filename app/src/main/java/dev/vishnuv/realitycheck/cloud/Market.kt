package dev.vishnuv.realitycheck.cloud

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.net.Uri
import android.util.Log
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageMetadata
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.data.SettingsRepository
import dev.vishnuv.realitycheck.market.Listing
import dev.vishnuv.realitycheck.market.MarketCache
import dev.vishnuv.realitycheck.market.MarketConfig
import dev.vishnuv.realitycheck.market.StillStore
import dev.vishnuv.realitycheck.market.MarketFeed
import dev.vishnuv.realitycheck.market.MarketLinks
import dev.vishnuv.realitycheck.market.PackRejected
import dev.vishnuv.realitycheck.market.SignedOutException
import dev.vishnuv.realitycheck.market.installChecked
import dev.vishnuv.realitycheck.market.installUnlessStopped
import dev.vishnuv.realitycheck.market.nextFeed
import dev.vishnuv.realitycheck.market.reuseSubmission
import dev.vishnuv.realitycheck.market.submissionRetryMs
import dev.vishnuv.realitycheck.market.parseListing
import dev.vishnuv.realitycheck.market.parseMarketConfig
import dev.vishnuv.realitycheck.overlay.SceneArt
import dev.vishnuv.realitycheck.overlay.Scenes
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.pack.Pack
import dev.vishnuv.realitycheck.pack.PackRead
import dev.vishnuv.realitycheck.pack.PackReader
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.ui.builder.KitStyle
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import dev.vishnuv.realitycheck.stats.Stats

// How a submission stands, as the creator sees it. reason: why it was refused, in the server's words. note: the
// reviewer's or the server's note on a refusal, untrusted text (refusalNoteText decides what of it is shown).
data class SubmissionState(val status: String, val reason: String?, val listingId: String?, val note: String? = null)

// The market from the app's side: the list, stills, packs to try or use, and what a creator does (join, submit,
// withdraw). Everything from the network is untrusted: listings go through parseListing, packs through PackReader.
// Nothing here logs listing text, handles or file names; ids and error classes only.
@Singleton
class Market @Inject constructor(
    @ApplicationContext private val context: Context,
    private val packs: PackStore,
    @Suppress("unused") private val settings: SettingsRepository,
    account: Account,
) {
    private val db get() = FirebaseFirestore.getInstance()
    private val functions get() = FirebaseFunctions.getInstance(REGION)
    private val storage get() = FirebaseStorage.getInstance()
    private val auth get() = FirebaseAuth.getInstance()

    private val prefs = context.getSharedPreferences(MARKET_PREFS, Context.MODE_PRIVATE)
    val links = MarketLinks(PrefsValues(prefs))

    private val cache = MarketCache(File(context.cacheDir, "market/packs"))
    // Stills as downloaded: the memory copies go when the app is out of sight, these stay for the next visit
    private val stillFiles = StillStore(File(context.cacheDir, "market/stills"))
    private val feedState = MutableStateFlow<MarketFeed>(MarketFeed.Loading)
    // Bounded by the bytes the pictures hold, not by how many there are: a stage-size still is far bigger than a tile's
    private val stills = object : LruCache<String, ImageBitmap>(STILLS_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.asAndroidBitmap().byteCount
    }
    // One download or install at a time: a double tap must not fetch or install a scene twice
    private val packLock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    // Listing ids whose use count is on its way to the server (countUse)
    private val counting: MutableSet<String> = ConcurrentHashMap.newKeySet()

    init {
        // The process stays up for hours while the overlay plays over reels, so the stills go once the app's screens
        // are out of sight. Registered once: Market is a singleton.
        context.registerComponentCallbacks(object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) trimStills()
            }
            override fun onConfigurationChanged(newConfig: Configuration) = Unit
            @Suppress("OVERRIDE_DEPRECATION")
            override fun onLowMemory() = trimStills()
        })
        // Another account signing in finds none of the last one's submissions or live listings
        scope.launch { account.user.collect { user -> user?.uid?.let(links::signedIn) } }
    }

    // Lets go of every decoded still. Pictures a screen still draws stay until it lets go of them; the next one is
    // fetched again.
    fun trimStills() = stills.evictAll()

    // The account was deleted: its submissions and live listings are gone from the server
    fun forgetAccount() = links.forgetAccount()

    // Packs for trying a scene on the stage. They never reach the user's scene list, and a new start empties them.
    val stageStore: PackStore by lazy {
        PackStore(File(context.cacheDir, "market/stage").apply { deleteRecursively(); mkdirs() })
    }

    fun feed(): Flow<MarketFeed> = feedState.asStateFlow()

    // Fetches the list again. A failure keeps the list on screen and marks it offline (nextFeed). Only the list is
    // fetched: stills come through still(), and a pack only when someone taps.
    suspend fun refresh() {
        val loaded = try {
            val snapshot = db.collection(LISTINGS)
                .whereEqualTo("status", "live")
                .orderBy("rank", Query.Direction.DESCENDING)
                .orderBy("publishedAt", Query.Direction.DESCENDING)
                .limit(LIST_LIMIT)
                .get().await()
            snapshot.documents.mapNotNull { doc -> doc.data?.let { parseListing(doc.id, it) } } to snapshot.metadata.isFromCache
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "List failed: ${e.javaClass.simpleName}")
            null
        }
        feedState.update { previous ->
            if (loaded == null) {
                nextFeed(previous, Result.failure(IllegalStateException()))
            } else {
                val next = nextFeed(previous, Result.success(loaded.first))
                // Served from what the phone kept, so it may be old: show it, and say there's no network
                if (loaded.second && next is MarketFeed.Ready) next.copy(offline = true) else next
            }
        }
    }

    // The terms version and collections. A document that isn't there is no collections; no network is an error.
    suspend fun config(): MarketConfig =
        parseMarketConfig(db.collection("config").document("market").get().await().data)

    // One live listing; null when it isn't in the market (taken down, or never was). Other failures are thrown.
    suspend fun listing(id: String): Listing? {
        if (id.isEmpty() || id.contains('/')) return null
        val doc = try {
            db.collection(LISTINGS).document(id).get().await()
        } catch (e: FirebaseFirestoreException) {
            // The rules show a listing only while it is live, so a taken-down one reads as refused
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED || e.code == FirebaseFirestoreException.Code.NOT_FOUND) return null
            throw e
        }
        return doc.data?.let { parseListing(doc.id, it) }
    }

    // One of a listing's stills, decoded to fit sizePx. Null when it can't be had; a tile just shows no picture.
    suspend fun still(listing: Listing, stage: Int, sizePx: Int): ImageBitmap? {
        val path = listing.stills.getOrNull(stage) ?: return null
        val key = "${listing.id}:${listing.revision}:$stage:$sizePx"
        stills.get(key)?.let { return it }
        return try {
            val kept = withContext(Dispatchers.IO) { stillFiles.read(path) }
            val bytes = kept ?: storage.reference.child(path).getBytes(MAX_STILL_BYTES).await()
            val image = try {
                withContext(Dispatchers.Default) { SceneArt.decodeBytes(bytes, sizePx).asImageBitmap() }
            } catch (e: Exception) {
                if (kept != null) withContext(Dispatchers.IO) { stillFiles.drop(path) }
                throw e
            }
            if (kept == null) withContext(Dispatchers.IO) { stillFiles.write(path, bytes) }
            stills.put(key, image)
            image
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Still failed for ${listing.id}: ${e.javaClass.simpleName}")
            null
        }
    }

    // A picture of this listing at this stage that is already in memory, of any size; null when none is. A tile's
    // picture is enough to stand in while the stage-size one is decoded.
    fun peekStill(listing: Listing, stage: Int): ImageBitmap? {
        val prefix = "${listing.id}:${listing.revision}:$stage:"
        return stills.snapshot().entries.firstOrNull { it.key.startsWith(prefix) }?.value
    }

    // Downloads the pack into the stage store, to play before choosing it. Returns its local id there.
    // trim: keep only the newest few there. A scene's page passes false and deletes its own copy when it closes
    // (leaveStage), so opening it never pushes out the pack the market's stage is standing on.
    suspend fun prepareStage(listing: Listing, trim: Boolean = true, progress: (Float) -> Unit): String = packLock.withLock {
        val pack = readPack(listing, progress)
        // A page that closes mid-install would lose the id (and with trim off the copy would stay until a restart),
        // so a copy whose caller is gone by the end is deleted at once
        installUnlessStopped(stageStore) {
            val localId = stageStore.install(pack).localId
            // Only the newest few stay: the stage plays one scene at a time
            if (trim) stageStore.list().dropLast(KEEP_STAGE).forEach { stageStore.delete(it.localId) }
            localId
        }
    }

    // A scene page is done with its copy in the stage store
    fun leaveStage(localId: String) {
        stageStore.delete(localId)
    }

    // A pack on the stage whose frames won't decode: it leaves the stage store and its download is dropped, so a
    // later tap fetches it afresh
    fun dropStage(listing: Listing, localId: String) {
        stageStore.delete(localId)
        cache.drop(listing.id, listing.revision)
    }

    // Whether the picked scene is the copy of this listing's current revision. Reads prefs: off the main thread.
    fun isInUse(listing: Listing, picked: SceneRef): Boolean {
        val local = (picked as? SceneRef.Installed)?.localId ?: return false
        return links.listingFor(local) == listing.id && links.installed(listing.id, listing.revision) == local
    }

    // Puts the scene in the user's own list, once per revision. An installed revision is returned without a download.
    suspend fun use(listing: Listing, progress: (Float) -> Unit): String = packLock.withLock {
        val have = withContext(Dispatchers.IO) { links.installed(listing.id, listing.revision)?.takeIf { packs.get(it) != null } }
        if (have != null) {
            countUse(listing.id)
            return@withLock have
        }
        val pack = readPack(listing, progress)
        withContext(Dispatchers.IO) {
            // Kept only if its frames decode too: a pack can pass PackReader and still not play
            val localId = try {
                installChecked(packs, pack) { Scenes.prepareInstalled(it, packs) != null }
            } catch (e: PackRejected) {
                cache.drop(listing.id, listing.revision)
                Log.w(TAG, "Pack of ${listing.id} won't play")
                // A live listing passed the server's check, so this is our bug. A fixed message: no reason or file names
                Stats.error("market pack won't play", IllegalStateException("market pack won't play"))
                throw e
            }
            links.recordInstall(localId, listing.id, listing.revision)
            // Installed; the download isn't needed again
            cache.drop(listing.id, listing.revision)
            countUse(listing.id)
            localId
        }
    }

    // Tells the server this phone used the listing, once per phone per listing. It runs on its own scope after Use it
    // has succeeded, so it never delays or fails it; a failed call isn't recorded, and the next Use it tries again.
    // A listing with a count on its way isn't sent again, so two Use it taps a second apart (the market, then the
    // scene page) call once. The log has a fixed text: no id, no message.
    private fun countUse(listingId: String) {
        if (!counting.add(listingId)) return
        scope.launch {
            try {
                if (links.counted(listingId)) return@launch
                functions.getHttpsCallable("countListingUse", ONE_USE_TOKEN).call(mapOf("listingId" to listingId)).await()
                links.recordCounted(listingId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "count failed")
            } finally {
                counting.remove(listingId)
            }
        }
    }

    // The pack, from the cache or downloaded. One that PackReader refuses is deleted from the cache and PackRejected
    // thrown. All of it runs off the caller's thread, since files are touched throughout.
    private suspend fun readPack(listing: Listing, progress: (Float) -> Unit): Pack = withContext(Dispatchers.IO) {
        if (listing.bytes > MAX_PACK_BYTES) throw PackRejected("pack too large")
        val file = cache.file(listing.id, listing.revision)
        if (!file.isFile) download(listing, file, progress)
        progress(1f)
        when (val read = file.inputStream().buffered().use { PackReader.read(it) }) {
            is PackRead.Ok -> read.pack
            is PackRead.Rejected -> {
                cache.drop(listing.id, listing.revision)
                Log.w(TAG, "Pack of ${listing.id} rejected")
                Stats.error("market pack rejected", IllegalStateException("market pack rejected"))
                throw PackRejected(read.reason)
            }
        }
    }

    // Called only with packLock held, on the IO dispatcher
    private suspend fun download(listing: Listing, file: File, progress: (Float) -> Unit) {
        // A cancelled or killed download may have left its partial file; with the lock held no download is using one
        cache.clearPartials()
        // Written beside the cache file and renamed when whole, so a cut-off download is never read as a pack
        val part = cache.partial(listing.id, listing.revision)
        try {
            val task = storage.reference.child(listing.pack).getFile(part)
            task.addOnProgressListener { s ->
                if (s.totalByteCount > 0) progress((s.bytesTransferred.toFloat() / s.totalByteCount).coerceIn(0f, 1f))
            }
            try {
                task.await()
            } catch (e: CancellationException) {
                task.cancel()
                throw e
            }
            // The file is the server's word, which the phone doesn't trust to be small
            if (part.length() > MAX_PACK_BYTES) throw PackRejected("pack too large")
            check(part.renameTo(file)) { "Pack download failed" }
        } finally {
            part.delete()
        }
        cache.trim()
    }

    suspend fun join(handle: String, termsVersion: Int) {
        functions.getHttpsCallable("joinMarket").call(mapOf("handle" to handle, "termsVersion" to termsVersion)).await()
    }

    // The handle this account picked; null before joining or when signed out
    suspend fun myHandle(): String? {
        val uid = auth.currentUser?.uid ?: return null
        return db.collection("users").document(uid).get().await().getString("handle")
    }

    // The terms version this account accepted; null before it accepted any, or when signed out
    suspend fun myTerms(): Int? {
        val uid = auth.currentUser?.uid ?: return null
        return db.collection("users").document(uid).get().await().getLong("marketTerms")?.toInt()
    }

    // Offers a scene on this phone to the market, and returns the submission's id. The id is made once and kept, so
    // a retry after a lost reply finds the same submission and nothing is sent or counted twice.
    suspend fun submit(localId: String, name: String, idea: String, style: KitStyle, madeWith: String, jobId: String?, replaces: String?): String {
        val uid = auth.currentUser?.uid ?: throw SignedOutException()
        val submissionId = submissionIdFor(localId)
        val file = File(context.cacheDir, "market/upload/$submissionId.doompet")
        try {
            // The file may be there already (a retry): the rule then refuses the second write, and the first one stands
            uploadOnce(
                uploaded = false,
                refused = { (it as? StorageException)?.errorCode == StorageException.ERROR_NOT_AUTHORIZED },
                mark = {},
            ) {
                withContext(Dispatchers.IO) {
                    file.parentFile?.mkdirs()
                    file.outputStream().buffered().use { packs.export(localId, it) }
                    if (file.length() >= MAX_PACK_BYTES) throw PackRejected("pack too large")
                }
                storage.reference.child("submissions/$uid/$submissionId.doompet")
                    .putFile(Uri.fromFile(file), StorageMetadata.Builder().setContentType("application/octet-stream").build()).await()
            }
        } finally {
            file.delete()
        }
        val request = buildMap {
            put("submissionId", submissionId)
            put("name", name)
            put("idea", idea)
            put("style", style.name)
            put("madeWith", madeWith)
            if (jobId != null) put("jobId", jobId)
            if (replaces != null) put("replaces", replaces)
        }
        functions.getHttpsCallable("submitScene").call(request).await()
        return submissionId
    }

    // The id to submit this scene under: the one already made when reuseSubmission allows it, else a new one, kept
    // with the pack's revision.
    private suspend fun submissionIdFor(localId: String): String {
        val known = links.submissionFor(localId)
        val revision = withContext(Dispatchers.IO) { packs.get(localId)?.manifest?.revision }
        if (known != null) {
            // A submission the server doesn't have can't be read (the rules), and that reads as "still to send"
            val status = try {
                db.collection("submissions").document(known).get().await().getString("status")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            // An older record has no revision: it is taken as the same pack
            val recorded = links.submittedRevision(localId)
            if (reuseSubmission(status, sameRevision = recorded == null || recorded == revision)) return known
        }
        return UUID.randomUUID().toString().lowercase().also { links.recordSubmission(localId, it, revision) }
    }

    // Null when the submission isn't there or can't be read (the rules refuse a document that doesn't exist yet). The
    // listener ends at its first error, so it is started again after a pause for as long as someone collects.
    fun submission(id: String): Flow<SubmissionState?> = flow {
        var attempt = 0
        while (true) {
            db.collection("submissions").document(id).snapshots()
                .map { doc ->
                    val status = doc.getString("status")
                    if (status == null) null else SubmissionState(status, doc.getString("reason"), doc.getString("listingId"), doc.get("note") as? String)
                }
                .catch { emit(null) }
                .collect {
                    if (it != null) attempt = 0
                    emit(it)
                }
            delay(submissionRetryMs(attempt++))
        }
    }

    suspend fun withdraw(listingId: String) {
        functions.getHttpsCallable("withdrawListing").call(mapOf("listingId" to listingId)).await()
    }

    suspend fun report(listingId: String, reason: ReportReason) {
        functions.getHttpsCallable("reportListing", ONE_USE_TOKEN).call(mapOf("listingId" to listingId, "reason" to reason.wire)).await()
    }

    internal class PrefsValues(private val prefs: android.content.SharedPreferences) : KeyValues {
        override fun get(key: String): Any? = prefs.all[key]
        override fun put(key: String, value: Any) {
            prefs.edit().apply {
                when (value) {
                    is Boolean -> putBoolean(key, value)
                    is Int -> putInt(key, value)
                    else -> putString(key, value.toString())
                }
            }.apply()
        }
        override fun remove(key: String) = prefs.edit().remove(key).apply()
        override fun keys(): Set<String> = prefs.all.keys.toSet()
    }

    private companion object {
        const val TAG = "Market"
        const val REGION = "us-central1"
        const val LISTINGS = "listings"
        const val LIST_LIMIT = 200L
        // About 24 MB of decoded pictures
        const val STILLS_BYTES = 24 * 1024 * 1024
        // Stills are frames of the pack, whose files are capped at 1 MiB
        const val MAX_STILL_BYTES = 1024L * 1024
        // The cap on a pack (PackLimits)
        const val MAX_PACK_BYTES = 32L * 1024 * 1024
        const val KEEP_STAGE = 2
    }
}

// The links alone, for the reel service, which names the market listing a scene came from (Stats.sceneInUse).
// Reads prefs: call off the main thread.
fun marketLinks(context: Context) = MarketLinks(Market.PrefsValues(context.getSharedPreferences(MARKET_PREFS, Context.MODE_PRIVATE)))

private const val MARKET_PREFS = "market"
