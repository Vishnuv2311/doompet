package dev.vishnuv.realitycheck.ui.market

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.cloud.Market
import dev.vishnuv.realitycheck.data.SettingsRepository
import dev.vishnuv.realitycheck.market.ALL
import dev.vishnuv.realitycheck.market.Listing
import dev.vishnuv.realitycheck.market.MarketCollection
import dev.vishnuv.realitycheck.market.MarketError
import dev.vishnuv.realitycheck.market.MarketFeed
import dev.vishnuv.realitycheck.market.MarketSort
import dev.vishnuv.realitycheck.market.filterListings
import dev.vishnuv.realitycheck.market.sortForVisit
import dev.vishnuv.realitycheck.market.sortListings
import dev.vishnuv.realitycheck.market.stylesIn
import dev.vishnuv.realitycheck.ui.builder.KitStyle
import dev.vishnuv.realitycheck.market.marketError
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.overlay.Scenes
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.ui.onboarding.HappyMoment
import dev.vishnuv.realitycheck.ui.onboarding.HappyMoments
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import dev.vishnuv.realitycheck.stats.SceneSource
import dev.vishnuv.realitycheck.stats.StatEvent
import dev.vishnuv.realitycheck.stats.Stats

// How far "Throw one" moves the stage's own count
private const val THROW_STEP = 3

// The selection once the list changed: kept while that listing is still visible, else the first one (null when
// nothing is visible).
fun selectionAfter(previous: String?, visible: List<Listing>): String? =
    if (previous != null && visible.any { it.id == previous }) previous else visible.firstOrNull()?.id

// How many scenes the market holds for this person: the list without the creators they hid
fun doorCount(feed: MarketFeed, hidden: Set<String>): Int? =
    (feed as? MarketFeed.Ready)?.let { filterListings(it.listings, ALL, hidden).size }

// "Throw one": the stage's count goes up by 3 and stops at the limit; one more throw there starts over at 0, healthy
// (owner's decision, 2026-11-06). Today's real count never changes.
fun stageCountAfterThrow(stageCount: Int, limit: Int): Int {
    val l = limit.coerceAtLeast(1)
    return if (stageCount >= l) 0 else minOf(stageCount + THROW_STEP, l)
}

// What the market screen shows. Nothing here holds a handle or text from a listing beyond the listings themselves.
@Immutable
data class MarketUiState(
    val feed: MarketFeed = MarketFeed.Loading,
    val chip: String = ALL,
    // How the tray orders its scenes, and the visit it belongs to (null before the first). A new visit opens on Hot;
    // a rotation, or back from a page opened from the market, keeps it (enter, sortForVisit).
    val sort: MarketSort = MarketSort.HOT,
    val visit: Int? = null,
    val collections: List<MarketCollection> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val selected: String? = null,
    // The selected listing's pack in the stage store, once it has been fetched and read; null shows the still
    val stageLocalId: String? = null,
    // The count the stage shows; only Throw one moves it, today's real count stays
    val stageCount: Int = 0,
    // The selected listing's pack for the stage is coming
    val downloading: Boolean = false,
    // The listing Use it is downloading (one at a time); how far it has come is MarketViewModel.useProgress, kept
    // out of this state so a tick redraws only the button
    val usingId: String? = null,
    val error: MarketError? = null,
    // The listing whose current revision is the scene in use, if it is one
    val inUseListing: String? = null,
    // Listings whose pack failed PackReader: shown as stills, and Use it is off
    val broken: Set<String> = emptySet(),
    // Goes up each time Use it finished, for the toast and the confirm haptic
    val usedCount: Int = 0,
    // A pull on the tray is fetching the list again
    val refreshing: Boolean = false,
) {
    fun visible(): List<Listing> = sortListings(curated(), sort)

    // The shown listings in the query's order (rank, then newest), which the admin's shelves keep
    fun curated(): List<Listing> = (feed as? MarketFeed.Ready)?.let { filterListings(it.listings, chip, hidden) }.orEmpty()

    // The styles some shown listing has, for the chips
    fun styles(): List<KitStyle> =
        (feed as? MarketFeed.Ready)?.let { stylesIn(filterListings(it.listings, ALL, hidden)) }.orEmpty()

    val offline: Boolean get() = (feed as? MarketFeed.Ready)?.offline == true || error == MarketError.Offline
}

@HiltViewModel
class MarketViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val market: Market,
    private val settings: SettingsRepository,
    private val happyMoments: HappyMoments,
) : ViewModel() {
    private val _state = MutableStateFlow(MarketUiState())
    val state: StateFlow<MarketUiState> = _state.asStateFlow()

    private val _useProgress = MutableStateFlow(0f)
    // How far the pack Use it is getting has come (0 to 1)
    val useProgress: StateFlow<Float> = _useProgress.asStateFlow()

    private var limit = 1
    // False when the phone has animations off: scenes show stills and no pack is fetched for the stage
    private var live = true
    private var stageJob: Job? = null
    private var useJob: Job? = null
    // What a retry does again
    private var retryAction: (() -> Unit)? = null
    // Throw one was pressed before the selected scene was playing: it lands once the stage says it is ready
    private var pendingThrow = false

    init {
        viewModelScope.launch {
            market.feed().collect { feed -> _state.update { reselect(it.copy(feed = feed)) } }
        }
        viewModelScope.launch {
            settings.hiddenCreators.collect { hidden -> _state.update { reselect(it.copy(hidden = hidden)) } }
        }
        loadConfig()
    }

    // Called each time the screen opens: today's limit, and a fresh list. The stage starts healthy, so every scene is
    // seen alive first; Throw one moves it on. Today's count only shows in the top bar.
    fun open(limit: Int, live: Boolean) {
        this.limit = limit
        this.live = live
        _state.update { it.copy(stageCount = 0, error = null) }
        viewModelScope.launch { market.refresh() }
        if (_state.value.collections.isEmpty()) loadConfig()
    }

    // The limit changed while the screen is open: Throw one steps toward the new one
    fun bind(limit: Int) {
        this.limit = limit
    }

    fun setChip(id: String) {
        _state.update { reselect(it.copy(chip = id)) }
    }

    // A sort from the sheet: the same scenes in another order, so the selection stays
    fun setSort(sort: MarketSort) {
        _state.update { reselect(it.copy(sort = sort)) }
    }

    // The market screen came in for a visit (MainActivity counts them). This model belongs to the activity and
    // outlives the screen, so this is what makes a sort last one visit: a new one opens on Hot, the same one keeps it.
    fun enter(visit: Int) {
        _state.update { reselect(it.copy(sort = sortForVisit(it.visit, visit, it.sort), visit = visit)) }
    }

    // A tap on a tile. The pack downloads now (and not before), while the still stands in. The same tile again does
    // nothing while its stage is playing or coming.
    fun select(id: String) {
        val now = _state.value
        val listing = now.visible().firstOrNull { it.id == id } ?: return
        if (id == now.selected && (now.stageLocalId != null || now.downloading || id in now.broken)) return
        if (id != now.selected) pendingThrow = false
        stageJob?.cancel()
        _state.update {
            it.copy(
                selected = id,
                stageLocalId = if (id == it.selected) it.stageLocalId else null,
                // Another scene starts healthy; going back to one starts it healthy again
                stageCount = if (id == it.selected) it.stageCount else 0,
                downloading = live && id !in it.broken,
                error = null,
            )
        }
        if (live && id !in now.broken) startStage(listing)
    }

    private fun startStage(listing: Listing) {
        stageJob?.cancel()
        stageJob = viewModelScope.launch {
            try {
                // The stage shows a spinner only, so the download's progress isn't followed
                val localId = market.prepareStage(listing) { }
                _state.update { if (it.selected == listing.id) it.copy(stageLocalId = localId, downloading = false) else it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(listing.id, e) { select(listing.id) }
            }
        }
    }

    // One hit on the stage, and the stage's own count moves on by 3. A scene that isn't playing yet starts to come.
    // A throw before the scene plays waits for it, so it lands as a hit instead of the scene appearing already hit.
    fun throwOne() {
        val now = _state.value
        val id = now.selected ?: return
        if (now.stageLocalId == null && live && id !in now.broken) {
            pendingThrow = true
            if (!now.downloading) select(id)
            return
        }
        _state.update { it.copy(stageCount = stageCountAfterThrow(it.stageCount, limit)) }
    }

    // The stage's live scene has appeared
    fun stageReady() {
        if (!pendingThrow) return
        pendingThrow = false
        _state.update { it.copy(stageCount = stageCountAfterThrow(it.stageCount, limit)) }
    }

    // Use it: free. The pack is installed (or found installed) and becomes the picked scene.
    fun use() {
        val now = _state.value
        val listing = now.visible().firstOrNull { it.id == now.selected } ?: return
        if (useJob?.isActive == true || listing.id in now.broken || now.inUseListing == listing.id) return
        _useProgress.value = 0f
        _state.update { it.copy(usingId = listing.id, error = null) }
        useJob = viewModelScope.launch {
            try {
                // The callback may come on an IO thread; it only writes the progress
                val localId = market.use(listing) { p -> _useProgress.value = p }
                settings.setScene(SceneRef.Installed(localId))
                Stats.log(StatEvent.ScenePicked(SceneRef.Installed(localId), SceneSource.MARKET, listing.id))
                happyMoments.happened(HappyMoment.MARKET_SCENE)
                _state.update { it.copy(usingId = null, inUseListing = listing.id, usedCount = it.usedCount + 1) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(usingId = null) }
                fail(listing.id, e) { use() }
            }
        }
    }

    // A pull on the tray: the list and the shelves again. The list that was there stays until the new one comes.
    fun pullRefresh() {
        if (_state.value.refreshing) return
        _state.update { it.copy(refreshing = true, error = null) }
        loadConfig()
        viewModelScope.launch {
            try {
                market.refresh()
            } finally {
                _state.update { it.copy(refreshing = false) }
            }
        }
    }

    // After a failure the list stays; this asks for it again and does what failed once more
    fun retry() {
        val again = retryAction
        retryAction = null
        _state.update { it.copy(error = null) }
        viewModelScope.launch { market.refresh() }
        loadConfig()
        again?.invoke()
    }

    // Which listing is the scene in use: only when the scene is a copy of that listing's current revision
    fun markInUse(inUse: SceneRef) {
        viewModelScope.launch {
            val listingId = withContext(Dispatchers.IO) {
                val local = (inUse as? SceneRef.Installed)?.localId ?: return@withContext null
                val id = market.links.listingFor(local) ?: return@withContext null
                val revision = (_state.value.feed as? MarketFeed.Ready)?.listings?.firstOrNull { it.id == id }?.revision
                    ?: return@withContext null
                id.takeIf { market.links.installed(id, revision) == local }
            }
            _state.update { it.copy(inUseListing = listingId) }
        }
    }

    // A listing's picture at one of its stages (stageAt picks it from a count)
    suspend fun still(listing: Listing, stage: Int, px: Int): ImageBitmap? = market.still(listing, stage, px)

    // A picture of the listing at that stage already in memory, of any size
    fun peekStill(listing: Listing, stage: Int): ImageBitmap? = market.peekStill(listing, stage)

    // The stage's scene, read from the stage store. Null when it can't be made: a pack that passed the reader but
    // whose frames won't decode (Scenes.prepare would show the cat). That listing is then marked broken: the stage
    // keeps its still, Use it is off, and its downloaded file is dropped.
    suspend fun prepareScene(localId: String, @Suppress("UNUSED_PARAMETER") px: Int): PreparedScene? {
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
        val now = _state.value
        // Only the pack that is on the stage now
        if (now.stageLocalId != localId) return
        val listing = (now.feed as? MarketFeed.Ready)?.listings?.firstOrNull { it.id == now.selected } ?: return
        _state.update {
            if (it.stageLocalId == localId) it.copy(stageLocalId = null, error = MarketError.Broken, broken = it.broken + listing.id) else it
        }
        withContext(Dispatchers.IO) { market.dropStage(listing, localId) }
    }

    private fun fail(id: String, e: Throwable, again: () -> Unit) {
        when (val error = marketError(e)) {
            MarketError.Gone -> {
                // The list is fetched again, and the listing leaves it
                _state.update { it.copy(error = error, downloading = false) }
                viewModelScope.launch { market.refresh() }
            }
            MarketError.Broken -> _state.update { it.copy(error = error, downloading = false, broken = it.broken + id) }
            // Signed out or refused don't happen for a free download; anything else reads as no network
            else -> {
                retryAction = again
                _state.update { it.copy(error = MarketError.Offline, downloading = false) }
            }
        }
    }

    // The market screen is gone: its stills go with it, so none outlives the screen in a process that keeps running
    // under the overlay
    override fun onCleared() {
        market.trimStills()
    }

    // A list or filter change: the selection stays when it can, else the first, whose pack isn't fetched
    private fun reselect(s: MarketUiState): MarketUiState {
        val selected = selectionAfter(s.selected, s.visible())
        if (selected == s.selected) return s
        stageJob?.cancel()
        return s.copy(selected = selected, stageLocalId = null, downloading = false, stageCount = 0)
    }

    private fun loadConfig() {
        viewModelScope.launch {
            try {
                val config = market.config()
                _state.update { it.copy(collections = config.collections) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // No collections: All is still there
            }
        }
    }
}

// What the Scenes screen's market card needs: how many scenes the market holds (hidden creators left out). The list is fetched once per
// process when the card first shows (the market screen refreshes it each time it opens); no network leaves the
// count unknown, and the card says so without a number.
@HiltViewModel
class MarketDoorViewModel @Inject constructor(
    private val market: Market,
    settings: SettingsRepository,
) : ViewModel() {
    val count: StateFlow<Int?> = combine(market.feed(), settings.hiddenCreators, ::doorCount)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch {
            if (market.feed().first() is MarketFeed.Loading) market.refresh()
        }
    }
}
