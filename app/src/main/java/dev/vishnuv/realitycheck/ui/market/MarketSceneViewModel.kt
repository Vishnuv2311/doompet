package dev.vishnuv.realitycheck.ui.market

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vishnuv.realitycheck.cloud.Market
import dev.vishnuv.realitycheck.cloud.ReportReason
import dev.vishnuv.realitycheck.data.SettingsRepository
import dev.vishnuv.realitycheck.market.Listing
import dev.vishnuv.realitycheck.market.MarketError
import dev.vishnuv.realitycheck.market.MarketFeed
import dev.vishnuv.realitycheck.market.marketError
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.overlay.Scenes
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.ui.onboarding.HappyMoment
import dev.vishnuv.realitycheck.ui.onboarding.HappyMoments
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import dev.vishnuv.realitycheck.stats.SceneSource
import dev.vishnuv.realitycheck.stats.StatEvent
import dev.vishnuv.realitycheck.stats.Stats

// The reels one swipe on the page's pretend reel counts for
private const val SCROLL_STEP = 1

// The most reels a try-out day (a scene's page, the market's stage) runs to
const val PREVIEW_LIMIT = 30

// A try-out day's limit: the user's own, but at most PREVIEW_LIMIT, so a limit of 470 doesn't take 470 taps to
// reach the end (owner's decision, 2026-11-10). A limit below 1 counts as 1.
fun previewLimit(limit: Int): Int = limit.coerceIn(1, PREVIEW_LIMIT)

// "Scroll a reel": one more on the page's count, stopping at the limit; one more there starts over at 0, healthy
// (owner's decision, 2026-11-06). A limit below 1 counts as 1.
fun countAfterScroll(count: Int, limit: Int): Int {
    val l = limit.coerceAtLeast(1)
    return if (count >= l) 0 else minOf(count + SCROLL_STEP, l)
}

// How the Use it button reads on the page
internal fun pageUseLook(using: Boolean, inUse: Boolean, broken: Boolean): UseLook = when {
    using -> UseLook.GETTING
    inUse -> UseLook.IN_USE
    broken -> UseLook.OFF
    else -> UseLook.USE
}

// The one line under the stage, if there is something to say
internal fun pageNotice(error: MarketError?, broken: Boolean): String? = when {
    broken || error == MarketError.Broken -> BROKEN
    error == MarketError.Offline -> CANT_REACH
    else -> null
}

// Whether a new usedCount is a Use it that just finished: only a rise is. A count that went back (the page opened
// again, starting at 0) or stayed (a recomposition) says nothing.
internal fun announcesUse(announced: Int, used: Int): Boolean = used > announced

// A size the way a file manager says it
fun formatSize(bytes: Long): String = when {
    bytes < 1_000 -> "$bytes B"
    bytes < 1_000_000 -> "${bytes / 1_000} KB"
    else -> str(R.string.market_scene_view_model_mb, (bytes / 100_000) / 10, (bytes / 100_000) % 10)
}

// Where the page's listing stands
@Immutable
sealed interface PageListing {
    data object Loading : PageListing
    data class Ready(val listing: Listing) : PageListing

    // Not in the market any more (taken out, or never was)
    data object Gone : PageListing

    // The listing could not be read for want of a network
    data object Offline : PageListing
}

@Immutable
data class MarketSceneState(
    val listing: PageListing = PageListing.Loading,
    // The listing's pack in the stage store, once fetched and read; null shows the still
    val stageLocalId: String? = null,
    val downloading: Boolean = false,
    val using: Boolean = false,
    val inUse: Boolean = false,
    // The pack won't play: the still stays and Use it is off
    val broken: Boolean = false,
    val error: MarketError? = null,
    // Goes up each time Use it finished, for the toast and the confirm haptic
    val usedCount: Int = 0,
    // The report sheet: null while it is closed
    val report: ReportPhase? = null,
)

// One market scene's page. Nothing here logs a listing's words or handle.
@HiltViewModel
class MarketSceneViewModel @Inject constructor(
    private val market: Market,
    private val settings: SettingsRepository,
    private val happyMoments: HappyMoments,
) : ViewModel() {
    private val _state = MutableStateFlow(MarketSceneState())
    val state: StateFlow<MarketSceneState> = _state.asStateFlow()

    private val _useProgress = MutableStateFlow(0f)
    // How far the pack Use it is getting has come (0 to 1), kept out of the state so a tick redraws only the button
    val useProgress: StateFlow<Float> = _useProgress.asStateFlow()

    private val diskScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var openedId: String? = null
    // False when the phone has animations off: stills only, and no pack is fetched for the page's stage
    private var live = true
    private var loadJob: Job? = null
    private var stageJob: Job? = null
    private var useJob: Job? = null
    private var reportJob: Job? = null
    private var retryAction: (() -> Unit)? = null

    // The page opened (or opens again): the listing comes from the market's list, else from the server
    fun open(listingId: String, live: Boolean) {
        close()
        openedId = listingId
        this.live = live
        loadJob = viewModelScope.launch {
            val listing = try {
                (market.feed().first() as? MarketFeed.Ready)?.listings?.firstOrNull { it.id == listingId } ?: market.listing(listingId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(listing = PageListing.Offline) }
                return@launch
            }
            if (listing == null) {
                gone()
            } else {
                _state.update { it.copy(listing = PageListing.Ready(listing)) }
                // The tap that opened the page is the tap that fetches (usually from the cache the market's stage filled)
                if (live) startStage(listing)
            }
        }
    }

    // The page closed: nothing keeps running for it, and its copy of the pack leaves the stage store
    fun close() {
        loadJob?.cancel()
        stageJob?.cancel()
        useJob?.cancel()
        reportJob?.cancel()
        openedId = null
        retryAction = null
        // Deleting a pack's files is disk work: not on the main thread, and not in a scope this close may cancel
        _state.value.stageLocalId?.let { id -> diskScope.launch { market.leaveStage(id) } }
        // The model outlives the page (it is the activity's), so a page opened again starts blank, not on this visit
        _state.value = MarketSceneState()
    }

    private fun ready(): Listing? = (_state.value.listing as? PageListing.Ready)?.listing

    private fun startStage(listing: Listing) {
        stageJob?.cancel()
        _state.update { it.copy(downloading = true) }
        stageJob = viewModelScope.launch {
            try {
                val localId = market.prepareStage(listing, trim = false) { }
                _state.update { it.copy(stageLocalId = localId, downloading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(e) { startStage(listing) }
            }
        }
    }

    // A tap on the stage's victim or Throw one before the pack came (or after it failed offline): get it now
    fun wake() {
        val listing = ready() ?: return
        val now = _state.value
        if (!live || now.stageLocalId != null || now.downloading || now.broken) return
        startStage(listing)
    }

    // The picked scene may be this listing's copy: the button then reads In use
    fun markInUse(picked: SceneRef) {
        val listing = ready() ?: return
        viewModelScope.launch {
            val inUse = withContext(Dispatchers.IO) { market.isInUse(listing, picked) }
            _state.update { it.copy(inUse = inUse) }
        }
    }

    // Use it: free. The pack is installed (or found installed) and becomes the picked scene.
    fun use() {
        val listing = ready() ?: return
        val now = _state.value
        if (useJob?.isActive == true || now.broken || now.inUse) return
        _useProgress.value = 0f
        _state.update { it.copy(using = true, error = null) }
        useJob = viewModelScope.launch {
            try {
                // The callback may come on an IO thread; it only writes the progress
                val localId = market.use(listing) { p -> _useProgress.value = p }
                settings.setScene(SceneRef.Installed(localId))
                Stats.log(StatEvent.ScenePicked(SceneRef.Installed(localId), SceneSource.MARKET, listing.id))
                happyMoments.happened(HappyMoment.MARKET_SCENE)
                _state.update { it.copy(using = false, inUse = true, usedCount = it.usedCount + 1) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(using = false) }
                fail(e) { use() }
            }
        }
    }

    // The stage's scene, read from the stage store. Null when it can't be made (the pack passed the reader but its
    // frames won't decode): the page then keeps its still, Use it goes off, and the downloaded file is dropped.
    suspend fun prepareScene(localId: String): PreparedScene? {
        val scene = try {
            withContext(Dispatchers.IO) { Scenes.prepareInstalled(localId, market.stageStore) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        if (scene == null) stageBroken(localId)
        return scene
    }

    private suspend fun stageBroken(localId: String) {
        val listing = ready() ?: return
        if (_state.value.stageLocalId != localId) return
        _state.update { if (it.stageLocalId == localId) it.copy(stageLocalId = null, broken = true, error = MarketError.Broken) else it }
        withContext(Dispatchers.IO) { market.dropStage(listing, localId) }
    }

    // A listing's picture at one of its stages
    suspend fun still(listing: Listing, stage: Int, px: Int): ImageBitmap? = market.still(listing, stage, px)

    fun peekStill(listing: Listing, stage: Int): ImageBitmap? = market.peekStill(listing, stage)

    // Try again after "Can't reach the market.": the listing itself, or what failed last
    fun retry() {
        if (_state.value.listing is PageListing.Offline) {
            openedId?.let { open(it, live) }
            return
        }
        val again = retryAction
        retryAction = null
        _state.update { it.copy(error = null) }
        again?.invoke()
    }

    // ---- Report and hide ----

    fun openReport() {
        _state.update { it.copy(report = ReportPhase.Choosing) }
    }

    fun closeReport() {
        reportJob?.cancel()
        _state.update { it.copy(report = null) }
    }

    // Works signed out. Gone ends the page; any other failure leaves the reasons to tap again.
    fun report(reason: ReportReason) {
        val listing = ready() ?: return
        if (_state.value.report is ReportPhase.Sending) return
        _state.update { it.copy(report = ReportPhase.Sending(reason)) }
        reportJob = viewModelScope.launch {
            try {
                market.report(listing.id, reason)
                _state.update { it.copy(report = ReportPhase.Thanks) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val error = marketError(e)
                if (error == MarketError.Gone) gone() else _state.update { it.copy(report = ReportPhase.Failed(error, reason)) }
            }
        }
    }

    // Hides every scene by this creator on this phone, then hands back to the caller (which goes back)
    fun hideCreator(onHidden: () -> Unit) {
        val listing = ready() ?: return
        viewModelScope.launch {
            settings.hideCreator(listing.creator)
            onHidden()
        }
    }

    // ---- Failures ----

    private fun gone() {
        _state.update { it.copy(listing = PageListing.Gone, downloading = false, using = false, report = null) }
        viewModelScope.launch { market.refresh() }
    }

    private fun fail(e: Throwable, again: () -> Unit) {
        when (val error = marketError(e)) {
            MarketError.Gone -> gone()
            MarketError.Broken -> _state.update { it.copy(error = error, downloading = false, broken = true) }
            // Signed out or refused don't happen for a free download; anything else reads as no network
            else -> {
                retryAction = again
                _state.update { it.copy(error = MarketError.Offline, downloading = false) }
            }
        }
    }

    override fun onCleared() {
        close()
        // Its stage-size stills aren't needed once the page is gone
        market.trimStills()
    }
}
