package dev.vishnuv.realitycheck.ui.builder

import android.content.Context
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.firebase.functions.FirebaseFunctionsException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.cloud.Account
import dev.vishnuv.realitycheck.cloud.ClientIds
import dev.vishnuv.realitycheck.cloud.IdeaDeck
import dev.vishnuv.realitycheck.cloud.SceneIdea
import dev.vishnuv.realitycheck.cloud.SceneIdeas
import dev.vishnuv.realitycheck.cloud.builtInIdeas
import dev.vishnuv.realitycheck.cloud.Market
import dev.vishnuv.realitycheck.cloud.OurAi
import dev.vishnuv.realitycheck.cloud.ResultsWorker
import dev.vishnuv.realitycheck.cloud.SceneJob
import dev.vishnuv.realitycheck.cloud.SceneDeletedException
import dev.vishnuv.realitycheck.cloud.StartFailure
import dev.vishnuv.realitycheck.cloud.startFailure
import dev.vishnuv.realitycheck.cloud.startRefused
import dev.vishnuv.realitycheck.market.Listing
import dev.vishnuv.realitycheck.market.MarketError
import dev.vishnuv.realitycheck.market.MarketFeed
import dev.vishnuv.realitycheck.market.MarketLinks
import dev.vishnuv.realitycheck.market.asSource
import dev.vishnuv.realitycheck.market.marketError
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.overlay.SceneArt
import dev.vishnuv.realitycheck.overlay.Scenes
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.ui.market.CANT_REACH
import dev.vishnuv.realitycheck.ui.market.GONE
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Our AI makes a listing again from its idea, so a listing with none can only be made with Your AI
fun canMakeWithOurAi(listing: Listing): Boolean = enoughWords(listing.idea)

// The market's line for a listing that couldn't be had: null is a listing that isn't there
internal fun listingProblem(error: MarketError?): String = if (error == null || error == MarketError.Gone) GONE else CANT_REACH

// The offered count nearest a listing's, the smaller one on a tie; null when nothing is offered. Only ever one of
// the stops it is given, so no count is made up.
fun nearestStop(stops: List<Int>, frames: Int): Int? =
    stops.sorted().minByOrNull { kotlin.math.abs(it - frames) }

private const val IDEAS_SHOWN = 4

data class MakeState(
    val description: String = "",
    val style: KitStyle = KitStyle.CARTOON,
    // Null until the server says what's on offer
    val frames: Int? = null,
    val serverStops: List<Int> = emptyList(),
    // Each frame made alone, for more accuracy, at the server's dearer rate
    val ultra: Boolean = false,
    val photo: Uri? = null,
    val photoThumb: ImageBitmap? = null,
    // The price for this frame count, from the server; null until it answers
    val price: Int? = null,
    val priceFailed: Boolean = false,
    val signedIn: Boolean = false,
    val credits: Int? = null,
    // Frames a new account's first scene doesn't charge for (the server's offer), and whether this account spent it
    // (null: signed out or not known yet, which shows the offer)
    val freeSceneFrames: Int = 0,
    val freeSceneUsed: Boolean? = null,
    val job: SceneJob? = null,
    // The photo is uploading and the job starting
    val starting: Boolean = false,
    // Why Make, or signing in, didn't go: under the button
    val error: ProblemCopy? = null,
    // The photo won't open, or the server won't take it: under the photo
    val photoProblem: ProblemCopy? = null,
    // The failed job's sheet is up; dismissing it leaves the card
    val failureSheet: Boolean = false,
    // Counts up each time the words field should take the focus (Change words)
    val focusWords: Int = 0,
    // The finished scene, on this phone
    val madeLocalId: String? = null,
    val fetchFailed: Boolean = false,
    // The installed scene this one will replace
    val remaking: String? = null,
    // This build can sign in, so Our AI can be used at all
    val available: Boolean = true,
    // Frame count to the fewest and most minutes a job usually takes, from the server
    val waitMinutes: Map<Int, IntRange> = emptyMap(),
    // The price of each frame count below the chosen one, for the shop's "fewer frames" route
    val stopPrices: Map<Int, Int> = emptyMap(),
    // The finished scene's name, once it is on this phone
    val madeName: String? = null,
    // The photo of a job picked up again, for the waiting screen. Never sent: `photo` is what a new job sends.
    val briefPhoto: ImageBitmap? = null,
    // Make it mine: the listing asked for, the listing once it has come, while it comes, and why it didn't
    val listingId: String? = null,
    val fromListing: Listing? = null,
    val listingLoading: Boolean = false,
    val listingProblem: String? = null,
    // The ideas on offer under the words field
    val ideas: List<SceneIdea> = emptyList(),
) {
    // A remade scene keeps its frame count, even one that isn't offered for a new scene
    val stops: List<Int> get() = (serverStops + listOfNotNull(frames)).distinct().sorted()
    val busy: Boolean get() = starting || job?.running == true
    // The free frames this account may still have; the server's quote is what decides the price
    val freeSceneLeft: Int get() = if (freeSceneUsed == true) 0 else freeSceneFrames
}

// The frame count a new scene starts at: the most offered frames the free first scene covers, else the stop nearest
// a listing's count, else the server's default, else its smallest
fun firstFrames(stops: List<Int>, default: Int?, freeFrames: Int, listingFrames: Int? = null): Int? =
    stops.filter { freeFrames > 0 && it <= freeFrames }.maxOrNull()
        ?: listingFrames?.let { nearestStop(stops, it) }
        ?: default?.takeIf { it in stops }
        ?: stops.minOrNull()

// Words or a photo. From a listing its idea is the words and the photo is the victim, so the photo is needed.
private val MakeState.hasBrief: Boolean get() = when {
    listingLoading -> false
    fromListing != null -> photo != null && canMakeWithOurAi(fromListing)
    else -> enoughWords(description) || photo != null
}

fun MakeState.canMake(): Boolean =
    signedIn && !busy && frames != null && hasBrief && price != null && (credits ?: 0) >= price

// What the one big button does
enum class MakeAction { UNAVAILABLE, SIGN_IN, WAIT, MAKE, SHOP }

val MakeState.action: MakeAction get() = when {
    !available -> MakeAction.UNAVAILABLE
    !signedIn -> MakeAction.SIGN_IN
    busy || frames == null || price == null || !hasBrief -> MakeAction.WAIT
    (credits ?: 0) < price -> MakeAction.SHOP
    else -> MakeAction.MAKE
}

// Which screen the Make flow shows
sealed interface MakePhase {
    data object Compose : MakePhase
    data class Waiting(val job: SceneJob) : MakePhase
    // The job is done and the scene is on its way to this phone (or failed to come)
    data class Arriving(val failed: Boolean) : MakePhase
    data class Ready(val localId: String) : MakePhase
}

val MakeState.phase: MakePhase get() {
    val job = job ?: return MakePhase.Compose
    return when {
        job.running -> MakePhase.Waiting(job)
        job.status != "done" -> MakePhase.Compose
        madeLocalId != null -> MakePhase.Ready(madeLocalId)
        else -> MakePhase.Arriving(fetchFailed)
    }
}

// A job picked up again after the app was closed has nothing in the composer; it gets the job's brief
internal val MakeState.composerEmpty: Boolean
    get() = fromListing == null && listingId == null && description.isBlank() && photo == null

// The failed job was Make it mine, in this visit or (picked up again) by the job's own record
val MakeState.failureFromListing: Boolean get() = fromListing != null || listingId != null || job?.fromListing != null

// Why the last job failed, or null if it didn't. The server's words only choose which of ours to show.
val MakeState.failure: JobFailure? get() {
    val job = job ?: return null
    if (job.running || job.status == "done") return null
    return jobFailure(job.error, job.refunded)
}

@HiltViewModel
class MakeViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val account: Account,
    private val ourAi: OurAi,
    private val store: PackStore,
    private val market: Market,
    private val links: MarketLinks,
    private val sceneIdeas: SceneIdeas,
) : ViewModel() {
    private val _state = MutableStateFlow(MakeState(available = account.signInReady))
    val state = _state.asStateFlow()
    val signInReady: Boolean get() = account.signInReady
    private val ids = ClientIds { UUID.randomUUID().toString() }
    private var pricing: Job? = null
    private var watching: Job? = null
    private var quoting: Job? = null
    // The job whose kept photo was already tried, so one that won't decode isn't retried on every update
    private var photoTriedFor: String? = null
    // Asked again each time the builder opens: the admin portal may have changed them
    private var optionsFresh = false
    private var ideaDeck = IdeaDeck(builtInIdeas())
    private var loadingIdeas: Job? = null
    // The failed job whose sheet has shown: a failure stops the person once, not on every update
    private var sheetShownFor: String? = null

    init {
        viewModelScope.launch { account.credits.collect { credits -> _state.update { it.copy(credits = credits) } } }
        viewModelScope.launch { account.freeSceneUsed.collect { used -> _state.update { it.copy(freeSceneUsed = used) } } }
        viewModelScope.launch {
            account.user.map { it != null }.distinctUntilChanged().collect { signedIn ->
                _state.update { it.copy(signedIn = signedIn) }
                refreshPrice()
            }
        }
        resumeLast()
        // Finished jobs whose push was missed
        viewModelScope.launch {
            runCatching { ourAi.unfetchedScenes() }.getOrDefault(emptyList()).forEach { ResultsWorker.enqueueScene(context, it) }
        }
    }

    // The builder opened, for a new scene, to remake an installed one, or to make a market listing's idea with the
    // user's photo (fromListing). This model outlives the screen.
    fun open(remaking: String?, fromListing: String? = null) {
        optionsFresh = false
        loadIdeas()
        if (fromListing != null) {
            // The same listing again (back from another screen, a rotation): what was chosen stays
            if (fromListing == _state.value.listingId && _state.value.remaking == null) {
                refreshPrice()
                return
            }
            watching?.cancel()
            _state.update { it.fresh(null).copy(listingId = fromListing, listingLoading = true) }
            viewModelScope.launch { loadListing(fromListing) }
            refreshPrice()
            return
        }
        // Leaving a listing's copy: the next scene starts empty, and the last job shows as it would
        if (_state.value.listingId != null) {
            watching?.cancel()
            _state.update { it.fresh(remaking) }
            if (remaking == null) resumeLast() else viewModelScope.launch { prefill(remaking) }
            refreshPrice()
            return
        }
        if (remaking == null && _state.value.remaking == null) {
            resumeLast()
            refreshPrice()
            return
        }
        if (remaking == _state.value.remaking) {
            refreshPrice()
            return
        }
        watching?.cancel()
        _state.update { it.fresh(remaking) }
        if (remaking != null) viewModelScope.launch { prefill(remaking) }
        refreshPrice()
    }

    // From the market's list when it is loaded, else from the server. One that can't be had leaves the normal
    // composer, with the market's line for why.
    private suspend fun loadListing(id: String) {
        val listing = try {
            (market.feed().first() as? MarketFeed.Ready)?.listings?.firstOrNull { it.id == id } ?: market.listing(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val line = listingProblem(marketError(e))
            _state.update { if (it.listingId == id) it.copy(listingLoading = false, listingProblem = line) else it }
            return
        }
        if (listing == null) {
            _state.update { if (it.listingId == id) it.copy(listingLoading = false, listingProblem = listingProblem(null)) else it }
        } else if (_state.value.listingId == id) {
            fromListing(listing)
        }
    }

    // The listing's idea and style, fixed; Ultra Thinking off; frames at the offered count nearest the listing's
    // (picked in loadOptions, once the server says what's on offer)
    fun fromListing(listing: Listing) {
        _state.update {
            it.copy(
                listingId = listing.id, fromListing = listing, listingLoading = false, listingProblem = null,
                description = listing.idea, style = listing.style, ultra = false, frames = null, stopPrices = emptyMap(),
            )
        }
        refreshPrice()
    }

    private suspend fun prefill(localId: String) {
        val job = ourAi.jobFor(localId)?.let { ourAi.sceneJobNow(it) } ?: return
        fillFrom(job)
    }

    // The composer as the job had it: its words, style, frames and kept photo
    private fun fillFrom(job: SceneJob) {
        val style = KitStyle.entries.firstOrNull { it.name == job.style } ?: KitStyle.CARTOON
        _state.update { it.copy(description = job.description, style = style, frames = job.frames.takeIf { f -> f > 0 } ?: it.frames, ultra = job.ultra) }
        ourAi.keptPhoto(job.id)?.let { setPhoto(Uri.fromFile(it)) }
        refreshPrice()
    }

    // The failure is seen: its card goes, and the composer stays as it was
    private fun dropFailure(): SceneJob? {
        val job = _state.value.job?.takeIf { !it.running && it.status != "done" } ?: return null
        ourAi.markSeen(job.id)
        watching?.cancel()
        _state.update { it.copy(job = null, failureSheet = false) }
        return job
    }

    // Make it again. It pays only at the price its button showed (againLabel); otherwise, as after a restart with an
    // empty composer, it fills the composer from the job and the person taps Make.
    fun makeAgain() {
        val s = _state.value
        val starts = s.againStarts()
        val job = dropFailure() ?: return
        when {
            starts -> make()
            s.composerEmpty -> fillFrom(job)
        }
    }

    // The failure's card goes without anything else (OK, or on the way to a new photo or Your AI)
    fun dismissFailure() {
        dropFailure()
    }

    // Change words: the failure goes and the words field takes the focus, holding the job's words if it was empty
    fun changeWords() {
        val empty = _state.value.composerEmpty
        val job = dropFailure() ?: return
        if (empty) fillFrom(job)
        _state.update { it.copy(focusWords = it.focusWords + 1) }
    }

    // The words field took the focus: a rotation or a return to the tab doesn't take it again
    fun wordsFocused() = _state.update { it.copy(focusWords = 0) }

    fun dismissFailureSheet() = _state.update { it.copy(failureSheet = false) }

    // The problem under Make was read (OK)
    fun dismissError() = _state.update { it.copy(error = null) }

    // A listing's idea and style are its own
    fun moreIdeas() = _state.update { it.copy(ideas = ideaDeck.next(IDEAS_SHOWN)) }

    // New ideas each visit: at once from what this phone last read, then the server's for the next tap. The built-in
    // ones show only until the server's first answer.
    private fun loadIdeas() {
        loadingIdeas?.cancel()
        loadingIdeas = viewModelScope.launch {
            val cached = sceneIdeas.cached()
            if (cached.isNotEmpty()) ideaDeck = IdeaDeck(cached)
            moreIdeas()
            val fresh = sceneIdeas.fresh()
            if (fresh.isNotEmpty()) {
                ideaDeck = IdeaDeck(fresh)
                if (cached.isEmpty()) moreIdeas()
            }
        }
    }

    fun setDescription(text: String) = _state.update { if (it.fromListing != null) it else it.copy(description = text.take(MAX_DESCRIPTION)) }
    fun setStyle(style: KitStyle) = _state.update { if (it.fromListing != null) it else it.copy(style = style) }

    fun setFrames(frames: Int) {
        _state.update { it.copy(frames = frames) }
        refreshPrice()
    }

    fun setUltra(on: Boolean) {
        if (_state.value.fromListing != null) return
        _state.update { it.copy(ultra = on, stopPrices = emptyMap()) }
        refreshPrice()
    }

    fun setPhoto(photo: Uri?) {
        _state.update { it.copy(photo = photo, photoThumb = null, photoProblem = null, error = it.error?.takeUnless { e -> e.action == ProblemAction.PICK_PHOTO }) }
        if (photo == null) return
        viewModelScope.launch {
            val thumb = withContext(Dispatchers.IO) { runCatching { decodeThumb(context.contentResolver, photo, THUMB_PX).asImageBitmap() }.getOrNull() }
            if (thumb == null) _state.update { it.copy(photo = null, photoProblem = photoProblem()) }
            else _state.update { if (it.photo == photo) it.copy(photoThumb = thumb) else it }
        }
    }

    // What's on offer, keeping a frame count already chosen. Empty stops are as good as a failed call: nothing can be made.
    private suspend fun loadOptions() {
        if (optionsFresh && _state.value.frames != null) return
        val options = ourAi.options()
        check(options.frameStops.isNotEmpty()) { "Nothing on offer" }
        optionsFresh = true
        _state.update {
            it.copy(
                serverStops = options.frameStops,
                waitMinutes = options.waitMinutes,
                freeSceneFrames = options.freeSceneFrames,
                frames = it.frames ?: firstFrames(
                    options.frameStops, options.defaultFrames,
                    freeFrames = if (it.freeSceneUsed == true) 0 else options.freeSceneFrames,
                    listingFrames = it.fromListing?.frames,
                ),
            )
        }
    }

    // The last question wins: an older answer for another frame count is dropped with its coroutine. Frame counts show
    // before sign-in, as the screen does; the price needs an account.
    fun refreshPrice() {
        pricing?.cancel()
        _state.update { it.copy(price = null, priceFailed = false) }
        pricing = viewModelScope.launch {
            runCatching {
                loadOptions()
                val s = _state.value
                if (s.signedIn) ourAi.quote(s.frames!!, redo = false, ultra = s.ultra) else null
            }
                .onSuccess { price -> _state.update { it.copy(price = price) } }
                .onFailure { e ->
                    if (e is CancellationException) throw e
                    _state.update { it.copy(priceFailed = true) }
                }
        }
    }

    // The price of each frame count below the chosen one, for the shop's "fewer frames" route. A stop whose quote
    // fails is left out, and one answered after the choice changed is dropped.
    fun quoteStops() {
        val s = _state.value
        val frames = s.frames ?: return
        if (!s.signedIn) return
        quoting?.cancel()
        val below = s.stops.filter { it < frames }
        quoting = viewModelScope.launch {
            val prices = below.mapNotNull { stop ->
                runCatching { ourAi.quote(stop, redo = false, ultra = s.ultra) }
                    .onFailure { if (it is CancellationException) throw it }
                    .getOrNull()?.let { stop to it }
            }.toMap()
            _state.update { if (it.frames == frames && it.ultra == s.ultra) it.copy(stopPrices = prices) else it }
        }
    }

    // activityContext: the sign-in sheet shows over the activity
    // Closing the picker is the person's choice and says nothing; any other failure gets one plain line.
    fun signIn(activityContext: Context) = viewModelScope.launch {
        _state.update { it.copy(error = null) }
        try {
            account.signIn(activityContext)
        } catch (e: CancellationException) {
            throw e
        } catch (_: GetCredentialCancellationException) {
        } catch (_: Exception) {
            _state.update { it.copy(error = signInProblem()) }
        }
    }

    fun make() {
        val s = _state.value
        val price = s.price
        val frames = s.frames
        if (!s.canMake() || price == null || frames == null) return
        val description = s.description.trim()
        val listing = s.fromListing
        // A failed call may have reached the server: the same request keeps its id, so it can't pay twice
        val jobId = ids.idFor(listOf(description, s.style, frames, s.ultra, price, s.photo, s.remaking, listing?.id))
        _state.update { it.copy(starting = true, error = null, photoProblem = null, job = null, failureSheet = false, madeLocalId = null, madeName = null, briefPhoto = null, fetchFailed = false) }
        viewModelScope.launch {
            // Kept before the start, so a job whose reply was lost still credits the idea when its scene comes
            if (listing != null) withContext(Dispatchers.IO) { links.recordJobSource(jobId, listing.asSource()) }
            runCatching { ourAi.startScene(jobId, description, s.style.name, frames, price, s.ultra, s.photo, s.remaking, listing?.id) }
                .onSuccess {
                    ids.succeeded()
                    watch(jobId)
                }
                .onFailure { e ->
                    // Only a call that may have started the job keeps the credit waiting for it
                    val maybeStarted = e is FirebaseFunctionsException && !startRefused(e.code.name)
                    if (listing != null && !maybeStarted) withContext(Dispatchers.IO) { links.forgetJobSource(jobId) }
                    failed(e)
                }
            _state.update { it.copy(starting = false) }
        }
    }

    private fun failed(e: Throwable) {
        val functions = e as? FirebaseFunctionsException
        val failure = when {
            e is SceneDeletedException -> StartFailure.SceneDeleted
            // The photo itself won't read before anything is sent
            photoUnreadable(e) -> StartFailure.PhotoRefused
            else -> startFailure(functions?.code?.name, functions?.details, functions?.message, offline = isOffline(e))
        }
        val fromListing = _state.value.fromListing != null
        val problem = startProblem(failure, functions?.code?.name, fromListing)
        // Taken out of the market: the list drops it
        if (fromListing && functions?.code == FirebaseFunctionsException.Code.NOT_FOUND) viewModelScope.launch { market.refresh() }
        _state.update {
            it.copy(
                price = (failure as? StartFailure.PriceChanged)?.credits ?: it.price,
                error = if (failure == StartFailure.PhotoRefused) null else problem,
                photoProblem = if (failure == StartFailure.PhotoRefused) problem else null,
            )
        }
    }

    // The last job, if how it went hasn't been shown yet: the app may have been closed, and its notification opens here
    private fun resumeLast() {
        if (_state.value.job != null) return
        val jobId = ourAi.lastSceneId ?: return
        watch(jobId, quiet = !ourAi.isNews(jobId))
    }

    // Left the screen: a job that has ended has been seen, and isn't shown again
    fun left() {
        val job = _state.value.job ?: return
        if (job.running) return
        ourAi.markSeen(job.id)
        watching?.cancel()
        _state.update { it.copy(job = null, failureSheet = false, madeLocalId = null, madeName = null, briefPhoto = null, fetchFailed = false) }
    }

    // quiet: a job already seen isn't news, so it shows only if it's still running
    private fun watch(jobId: String, quiet: Boolean = false) {
        watching?.cancel()
        watching = viewModelScope.launch {
            var shown = !quiet
            ourAi.sceneJob(jobId).collect { job ->
                shown = shown || job?.running == true
                val failedNow = shown && job != null && !job.running && job.status != "done" && job.id != sheetShownFor
                if (failedNow) sheetShownFor = job.id
                if (shown) _state.update { it.copy(job = job, failureSheet = it.failureSheet || failedNow) }
                if (shown && job != null) loadBriefPhoto(job)
                if (shown && job?.status == "done") fetch(jobId)
            }
        }
    }

    // A job picked up again (no words in the state) shows its own photo on the waiting screen
    private suspend fun loadBriefPhoto(job: SceneJob) {
        val s = _state.value
        if (s.description.isNotBlank() || s.photo != null || s.briefPhoto != null || !job.hasPhoto || photoTriedFor == job.id) return
        photoTriedFor = job.id
        val photo = withContext(Dispatchers.IO) {
            ourAi.keptPhoto(job.id)?.let { file -> runCatching { SceneArt.decodeFile(file, THUMB_PX).asImageBitmap() }.getOrNull() }
        } ?: return
        _state.update { if (it.job?.id == job.id) it.copy(briefPhoto = photo) else it }
    }

    private suspend fun fetch(jobId: String) {
        runCatching { ourAi.fetchScene(jobId) }
            .onSuccess {
                val localId = ourAi.localIdFor(jobId)
                if (localId == null) {
                    // Nothing was installed and no scene is linked (it was deleted while this ran): show the failure,
                    // which the user can leave with Back
                    _state.update { it.copy(fetchFailed = true) }
                    return@onSuccess
                }
                val name = withContext(Dispatchers.IO) { store.get(localId)?.manifest?.name }?.takeIf { it.isNotBlank() }
                _state.update { it.copy(madeLocalId = localId, madeName = name, fetchFailed = false) }
            }
            .onFailure { _state.update { it.copy(fetchFailed = true) } }
    }

    fun retryFetch() {
        val jobId = _state.value.job?.id ?: return
        viewModelScope.launch { fetch(jobId) }
    }

    // The scene was used or left behind: the next one starts from scratch
    fun finish() {
        _state.value.job?.let { ourAi.markSeen(it.id) }
        watching?.cancel()
        _state.update { it.fresh(null) }
        refreshPrice()
    }

    suspend fun preview(localId: String, sizePx: Int): PreparedScene =
        withContext(Dispatchers.IO) { Scenes.prepare(context, SceneRef.Installed(localId), sizePx, store) }

    // A new scene's state: what the account and the server say stays
    private fun MakeState.fresh(remaking: String?) = MakeState(
        signedIn = signedIn, credits = credits, remaking = remaking, serverStops = serverStops,
        available = available, waitMinutes = waitMinutes, freeSceneFrames = freeSceneFrames, freeSceneUsed = freeSceneUsed,
    )

    private companion object {
        const val MAX_DESCRIPTION = 500
        const val THUMB_PX = 240
    }
}
