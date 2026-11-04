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
import dev.vishnuv.realitycheck.market.filterListings
import dev.vishnuv.realitycheck.market.marketError
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.overlay.Scenes
import dev.vishnuv.realitycheck.scene.SceneRef
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// How far "Throw one" moves the stage's own count
private const val THROW_STEP = 3

// The selection once the list changed: kept while that listing is still visible, else the first one (null when
// nothing is visible).
fun selectionAfter(previous: String?, visible: List<Listing>): String? =
    if (previous != null && visible.any { it.id == previous }) previous else visible.firstOrNull()?.id

// "Throw one": the stage's count goes up by 3 and stops at the limit. Today's real count never changes.
fun stageCountAfterThrow(stageCount: Int, limit: Int): Int {
    val l = limit.coerceAtLeast(1)
    return if (stageCount >= l) stageCount else minOf(stageCount + THROW_STEP, l)
}

// What the market screen shows. Nothing here holds a handle or text from a listing beyond the listings themselves.
@Immutable
data class MarketUiState(
    val feed: MarketFeed = MarketFeed.Loading,
    val chip: String = ALL,
    val collections: List<MarketCollection> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val selected: String? = null,
    // The selected listing's pack in the stage store, once it has been fetched and read; null shows the still
    val stageLocalId: String? = null,
    // The count the stage shows; only Throw one moves it, today's real count stays
    val stageCount: Int = 0,
    // How far the selected listing's pack for the stage has come (0 to 1); null when nothing is downloading
    val downloading: Float? = null,
    // The same for Use it
    val using: Float? = null,
    val error: MarketError? = null,
    // The listing whose current revision is the scene in use, if it is one
    val inUseListing: String? = null,
    // Listings whose pack failed PackReader: shown as stills, and Use it is off
    val broken: Set<String> = emptySet(),
    // Goes up each time Use it finished, for the toast and the confirm haptic
    val usedCount: Int = 0,
) {
    fun visible(): List<Listing> =
        (feed as? MarketFeed.Ready)?.let { filterListings(it.listings, chip, hidden) }.orEmpty()

    val offline: Boolean get() = (feed as? MarketFeed.Ready)?.offline == true || error == MarketError.Offline
}

@HiltViewModel
class MarketViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val market: Market,
    private val settings: SettingsRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(MarketUiState())
    val state: StateFlow<MarketUiState> = _state.asStateFlow()

    private var limit = 1
    // False when the phone has animations off: scenes show stills and no pack is fetched for the stage
    private var live = true
    private var stageJob: Job? = null
    private var useJob: Job? = null
    // What a retry does again
    private var retryAction: (() -> Unit)? = null

    init {
        viewModelScope.launch {
            market.feed().collect { feed -> _state.update { reselect(it.copy(feed = feed)) } }
        }
        viewModelScope.launch {
            settings.hiddenCreators.collect { hidden -> _state.update { reselect(it.copy(hidden = hidden)) } }
        }
        loadConfig()
    }

    // Called each time the screen opens: today's count and limit, and a fresh list. The stage starts at today's count.
    fun open(count: Int, limit: Int, live: Boolean) {
        this.limit = limit
        this.live = live
        _state.update { it.copy(stageCount = count, error = null) }
        viewModelScope.launch { market.refresh() }
        if (_state.value.collections.isEmpty()) loadConfig()
    }

    // Today's count moved while the screen is open (or the limit changed): the stage follows it
    fun bind(count: Int, limit: Int) {
        this.limit = limit
        _state.update { it.copy(stageCount = count) }
    }

    fun setChip(id: String) {
        _state.update { reselect(it.copy(chip = id)) }
    }

    // A tap on a tile. The pack downloads now (and not before), while the still stands in. The same tile again does
    // nothing while its stage is playing or coming.
    fun select(id: String) {
        val now = _state.value
        val listing = now.visible().firstOrNull { it.id == id } ?: return
        if (id == now.selected && (now.stageLocalId != null || now.downloading != null || id in now.broken)) return
        stageJob?.cancel()
        _state.update {
            it.copy(
                selected = id,
                stageLocalId = if (id == it.selected) it.stageLocalId else null,
                downloading = if (live && id !in it.broken) 0f else null,
                error = null,
            )
        }
        if (live && id !in now.broken) startStage(listing)
    }

    private fun startStage(listing: Listing) {
        stageJob?.cancel()
        stageJob = viewModelScope.launch {
            try {
                // The callback may come on an IO thread; it only writes to the state
                val localId = market.prepareStage(listing) { p ->
                    _state.update { if (it.selected == listing.id && it.downloading != null) it.copy(downloading = p) else it }
                }
                _state.update { if (it.selected == listing.id) it.copy(stageLocalId = localId, downloading = null) else it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(listing.id, e) { select(listing.id) }
            }
        }
    }

    // One hit on the stage, and the stage's own count moves on by 3. A scene that isn't playing yet starts to come.
    fun throwOne() {
        _state.update { it.copy(stageCount = stageCountAfterThrow(it.stageCount, limit)) }
        val now = _state.value
        val id = now.selected ?: return
        if (now.stageLocalId == null && now.downloading == null) select(id)
    }

    // Use it: free. The pack is installed (or found installed) and becomes the picked scene.
    fun use() {
        val now = _state.value
        val listing = now.visible().firstOrNull { it.id == now.selected } ?: return
        if (useJob?.isActive == true || listing.id in now.broken || now.inUseListing == listing.id) return
        _state.update { it.copy(using = 0f, error = null) }
        useJob = viewModelScope.launch {
            try {
                val localId = market.use(listing) { p ->
                    _state.update { if (it.using != null) it.copy(using = p) else it }
                }
                settings.setScene(SceneRef.Installed(localId))
                _state.update { it.copy(using = null, inUseListing = listing.id, usedCount = it.usedCount + 1) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(using = null) }
                fail(listing.id, e) { use() }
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

    // The stage's scene, read from the stage store. Null when it can't be made (the stage then keeps the still).
    suspend fun prepareScene(localId: String, px: Int): PreparedScene? = try {
        withContext(Dispatchers.IO) { Scenes.prepare(context, SceneRef.Installed(localId), px, market.stageStore) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private fun fail(id: String, e: Throwable, again: () -> Unit) {
        when (val error = marketError(e)) {
            MarketError.Gone -> {
                // The list is fetched again, and the listing leaves it
                _state.update { it.copy(error = error, downloading = null) }
                viewModelScope.launch { market.refresh() }
            }
            MarketError.Broken -> _state.update { it.copy(error = error, downloading = null, broken = it.broken + id) }
            // Signed out or refused don't happen for a free download; anything else reads as no network
            else -> {
                retryAction = again
                _state.update { it.copy(error = MarketError.Offline, downloading = null) }
            }
        }
    }

    // A list or filter change: the selection stays when it can, else the first, whose pack isn't fetched
    private fun reselect(s: MarketUiState): MarketUiState {
        val selected = selectionAfter(s.selected, s.visible())
        if (selected == s.selected) return s
        stageJob?.cancel()
        return s.copy(selected = selected, stageLocalId = null, downloading = null)
    }

    private fun loadConfig() {
        viewModelScope.launch {
            try {
                val config = market.config()
                _state.update { it.copy(collections = config.collections) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // No collections: All and Light on battery are still there
            }
        }
    }
}

// What the Scenes screen's market card needs: how many scenes the market holds. The list is fetched once per
// process when the card first shows (the market screen refreshes it each time it opens); no network leaves the
// count unknown, and the card says so without a number.
@HiltViewModel
class MarketDoorViewModel @Inject constructor(private val market: Market) : ViewModel() {
    val count: StateFlow<Int?> = market.feed().map { (it as? MarketFeed.Ready)?.listings?.size }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch {
            if (market.feed().first() is MarketFeed.Loading) market.refresh()
        }
    }
}
