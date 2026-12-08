package dev.vishnuv.realitycheck.cloud

// The frame counts Your AI offers. It costs nothing and isn't priced; Our AI's come from the server (ourAiOptions).
val YOUR_AI_FRAME_STOPS = listOf(10, 20, 30)
const val YOUR_AI_DEFAULT_FRAMES = 20

// As long as the server keeps a job's results (KEEP_RESULT_MS in functions/src/sceneJobs.ts)
private const val KEEP_RESULT_MS = 30 * 24 * 3600_000L

data class RedoState(
    val id: String,
    val frames: List<Int>,
    val status: String,
    val framesDone: Int,
    val error: String?,
    val refunded: Boolean,
) {
    val running: Boolean get() = status == "queued" || status == "running"
}

// A sceneJobs document as the app sees it
data class SceneJob(
    val id: String,
    val status: String,
    val description: String,
    val style: String,
    val frames: Int,
    val hasPhoto: Boolean,
    val framesDone: Int,
    val framesTotal: Int,
    val revision: Int,
    val packPath: String?,
    val error: String?,
    val refunded: Boolean,
    val createdAtMillis: Long,
    val redo: RedoState?,
    // Made one image per frame, rather than from sprite sheets
    val ultra: Boolean = true,
    // The credits it cost; null on a job the server hasn't priced (or from before prices were kept)
    val price: Int? = null,
    // The first fix of a sheet scene has been used, so the next one pays for every frame
    val freeFixUsed: Boolean = false,
    // The market listing whose idea this job made again (Make it mine), if any
    val fromListing: String? = null,
) {
    val running: Boolean get() = status == "queued" || status == "running"
}

data class OfferedPack(val productId: String, val credits: Int)

// What the server offers right now. The admin portal sets it, so it can change with no app update. A server from
// before freeFixFrames, freeSceneFrames and waitMinutes, or a portal that hasn't set them, gives 0 and no wait times.
data class OurAiOptions(
    val frameStops: List<Int>,
    val defaultFrames: Int?,
    val packs: List<OfferedPack>,
    // Frames a sheet scene's first fix doesn't charge for
    val freeFixFrames: Int = 0,
    // Frames a new account's first scene doesn't charge for; the account says whether it's spent (Account.freeSceneUsed)
    val freeSceneFrames: Int = 0,
    // Frame count to the fewest and most minutes a job usually takes
    val waitMinutes: Map<Int, IntRange> = emptyMap(),
)

fun parseOurAiOptions(data: Map<*, *>) = OurAiOptions(
    frameStops = (data["frameStops"] as? List<*>).orEmpty().mapNotNull { (it as? Number)?.toInt() },
    defaultFrames = (data["defaultFrames"] as? Number)?.toInt(),
    packs = (data["packs"] as? List<*>).orEmpty().mapNotNull { pack ->
        val map = pack as? Map<*, *> ?: return@mapNotNull null
        val productId = map["productId"] as? String ?: return@mapNotNull null
        val credits = (map["credits"] as? Number)?.toInt() ?: return@mapNotNull null
        OfferedPack(productId, credits)
    },
    freeFixFrames = (data["freeFixFrames"] as? Number)?.toInt()?.coerceAtLeast(0) ?: 0,
    freeSceneFrames = (data["freeSceneFrames"] as? Number)?.toInt()?.coerceAtLeast(0) ?: 0,
    waitMinutes = parseWaitMinutes(data["waitMinutes"]),
)

// { "10": [2, 6], ... }: keys come as strings. The server checks them already; anything odd is skipped here too.
private fun parseWaitMinutes(raw: Any?): Map<Int, IntRange> =
    (raw as? Map<*, *>).orEmpty().entries.mapNotNull { (key, value) ->
        val frames = key?.toString()?.toIntOrNull() ?: return@mapNotNull null
        val minutes = (value as? List<*>)?.map { (it as? Number)?.takeIf { n -> n.toDouble() == n.toInt().toDouble() }?.toInt() }
        val (min, max) = minutes?.takeIf { it.size == 2 } ?: return@mapNotNull null
        if (min == null || max == null || min < 1 || min > max) null else frames to min..max
    }.toMap()

// A job's packPath is the server's results/{uid}/{jobId}/r{revision}.doompet (sceneJobs.ts). Only the server writes
// it, but nothing else is ever downloaded for a job: another account's folder or any other path is refused.
fun packPathOk(path: String, uid: String?, jobId: String): Boolean {
    if (uid.isNullOrEmpty() || '/' in uid || '/' in jobId || jobId.isEmpty()) return false
    val revision = path.removePrefix("results/$uid/$jobId/r").takeIf { it.length < path.length }?.removeSuffix(".doompet")
        ?: return false
    return path.endsWith(".doompet") && revision.length in 1..6 && revision.all { it in '0'..'9' }
}

// The caller turns createdAt into milliseconds, which keeps Firestore out of this file. A job with no status isn't one.
fun parseSceneJob(id: String, data: Map<String, Any?>): SceneJob? {
    val status = data["status"] as? String ?: return null
    return SceneJob(
        id = id,
        status = status,
        description = data["description"] as? String ?: "",
        style = data["style"] as? String ?: "",
        frames = data.int("frames"),
        hasPhoto = data["hasPhoto"] == true,
        framesDone = data.int("framesDone"),
        framesTotal = data.int("framesTotal"),
        revision = data.int("revision"),
        packPath = data["packPath"] as? String,
        error = data["error"] as? String,
        refunded = data["refunded"] == true,
        createdAtMillis = (data["createdAt"] as? Number)?.toLong() ?: 0,
        redo = (data["redo"] as? Map<*, *>)?.let(::parseRedo),
        // A job from before sprite sheets has no such field, and was made per frame
        ultra = data["ultra"] != false,
        price = (data["price"] as? Number)?.toInt(),
        freeFixUsed = data["freeFixUsed"] == true,
        fromListing = data["fromListing"] as? String,
    )
}

private fun parseRedo(data: Map<*, *>) = RedoState(
    id = data["id"] as? String ?: "",
    frames = (data["frames"] as? List<*>).orEmpty().mapNotNull { (it as? Number)?.toInt() },
    status = data["status"] as? String ?: "",
    framesDone = (data["framesDone"] as? Number)?.toInt() ?: 0,
    error = data["error"] as? String,
    refunded = data["refunded"] == true,
)

private fun Map<String, Any?>.int(key: String) = (this[key] as? Number)?.toInt() ?: 0

sealed interface FetchPlan {
    data object Skip : FetchPlan
    data object Install : FetchPlan
    data class Replace(val localId: String) : FetchPlan
}

// What a finished job means on this phone. linkedLocalId: the scene it belongs to here. A job fetched before that
// has no link any more was deleted by the user, and stays deleted. dropped: the user deleted the scene while this
// job still ran for it, even a whole remake that had fetched nothing yet.
fun fetchPlan(job: SceneJob, fetchedRevision: Int, linkedLocalId: String?, dropped: Boolean = false): FetchPlan = when {
    dropped -> FetchPlan.Skip
    job.status != "done" || job.packPath == null || job.revision <= fetchedRevision -> FetchPlan.Skip
    linkedLocalId != null -> FetchPlan.Replace(linkedLocalId)
    fetchedRevision > 0 -> FetchPlan.Skip
    else -> FetchPlan.Install
}

// Whether the redo screen has new frames to bring in. lastRevision: what it last saw (null: it just opened). The plan
// covers a redo that finished while the screen was closed; the revision covers one the worker already fetched.
fun redoArrived(lastRevision: Int?, job: SceneJob, plan: FetchPlan): Boolean =
    plan != FetchPlan.Skip || (lastRevision != null && job.revision != lastRevision)

// Only a scene this phone made has a link: an imported copy carries the job's id but isn't this account's to pay for
fun canRedo(job: SceneJob?, linkedLocalId: String?, nowMillis: Long): Boolean =
    job != null && linkedLocalId != null && job.status == "done" && job.redo?.running != true &&
        job.createdAtMillis + KEEP_RESULT_MS > nowMillis

// The ids that make paying idempotent: a call that failed may still have reached the server, so asking again for
// the same thing must use the same id, and the server then finds the job instead of charging twice.
class ClientIds(private val newId: () -> String) {
    private var request: Any? = null
    private var id: String? = null

    fun idFor(request: Any): String {
        val current = id
        if (current != null && request == this.request) return current
        this.request = request
        return newId().also { id = it }
    }

    fun succeeded() {
        request = null
        id = null
    }
}

// A job's photo may be written once (firebase/storage.rules). If it landed but the reply was lost, the retry is
// refused, and that means it's there.
suspend fun uploadOnce(uploaded: Boolean, refused: (Throwable) -> Boolean, mark: () -> Unit, upload: suspend () -> Unit) {
    if (uploaded) return
    try {
        upload()
    } catch (e: Exception) {
        if (!refused(e)) throw e
    }
    mark()
}

sealed interface StartFailure {
    data class PriceChanged(val credits: Int) : StartFailure
    // A listing with no usable idea (or style) can't be made again with Our AI
    data object NoIdea : StartFailure
    data object NoCredits : StartFailure
    data object Paused : StartFailure
    data object SignedOut : StartFailure
    data object SceneDeleted : StartFailure
    // The phone couldn't reach the server
    data object Offline : StartFailure
    // The server is there but Our AI isn't on sale right now (no rate set, or the service is down)
    data object Unavailable : StartFailure
    // The uploaded photo isn't one the server takes
    data object PhotoRefused : StartFailure
    // Redo only: past the server's 30 days, or a redo of this scene is already on its way
    data object TooOld : StartFailure
    data object RedoRunning : StartFailure
    data object Other : StartFailure
}

// The scene a whole remake was for was deleted before the job started, so nothing was charged
class SceneDeletedException : IllegalStateException("That scene was deleted")

// Whether a failed startSceneJob call certainly didn't start the job. A lost reply or a call cut off may have reached
// the server, which charged for it, and then the link must stay for the result to land on the scene.
fun startRefused(code: String?): Boolean = code != null && code !in MAYBE_STARTED

private val MAYBE_STARTED = setOf("UNAVAILABLE", "DEADLINE_EXCEEDED", "INTERNAL", "UNKNOWN", "CANCELLED")

// code: the name of a FirebaseFunctionsException.Code. details: what the server sent with it. message: the server's
// own words, matched only where the server sends no code or detail of its own (functions/src/sceneJobs.ts), and never
// shown. offline: the call never reached the server.
fun startFailure(code: String?, details: Any?, message: String? = null, offline: Boolean = false): StartFailure = when {
    offline -> StartFailure.Offline
    code == "FAILED_PRECONDITION" -> {
        val map = details as? Map<*, *>
        ((map?.get("credits") as? Number)?.let { StartFailure.PriceChanged(it.toInt()) })
            ?: when {
                map?.get("reason") == "no_idea" -> StartFailure.NoIdea
                message == null -> StartFailure.Other
                message.contains("isn't available", ignoreCase = true) -> StartFailure.Unavailable
                message.contains("too old", ignoreCase = true) -> StartFailure.TooOld
                message.contains("already running", ignoreCase = true) -> StartFailure.RedoRunning
                else -> StartFailure.Other
            }
    }
    code == "INVALID_ARGUMENT" && message?.contains("photo", ignoreCase = true) == true -> StartFailure.PhotoRefused
    // A redo of a job the server no longer has
    code == "NOT_FOUND" && message?.contains("No such scene", ignoreCase = true) == true -> StartFailure.SceneDeleted
    code == "RESOURCE_EXHAUSTED" -> StartFailure.NoCredits
    code == "PERMISSION_DENIED" -> StartFailure.Paused
    code == "UNAUTHENTICATED" -> StartFailure.SignedOut
    // The phone reached Google but the function didn't answer (overloaded, being deployed)
    code == "UNAVAILABLE" -> StartFailure.Unavailable
    else -> StartFailure.Other
}

// A failed job or redo whose words or photo moderation refused. The server sends only English text for this
// ("This scene can't be made: the photo or words aren't allowed", Refusal in sceneJobs.ts); every other failure is
// a technical one.
fun refusedByModeration(error: String?): Boolean =
    error != null && (error.contains("aren't allowed", ignoreCase = true) || error.contains("can't be made:", ignoreCase = true))
