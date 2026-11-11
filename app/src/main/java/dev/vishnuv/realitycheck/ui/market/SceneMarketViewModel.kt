package dev.vishnuv.realitycheck.ui.market

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.functions.FirebaseFunctionsException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.cloud.Market
import dev.vishnuv.realitycheck.cloud.OurAi
import dev.vishnuv.realitycheck.cloud.SubmissionState
import dev.vishnuv.realitycheck.data.SettingsRepository
import dev.vishnuv.realitycheck.market.MarketChip
import dev.vishnuv.realitycheck.market.VisitAsk
import dev.vishnuv.realitycheck.market.marketAskDue
import dev.vishnuv.realitycheck.market.marketChip
import dev.vishnuv.realitycheck.market.marketTipDue
import dev.vishnuv.realitycheck.stats.Stats
import java.io.IOException
import dev.vishnuv.realitycheck.market.MAX_IDEA_LENGTH
import dev.vishnuv.realitycheck.market.MAX_NAME_LENGTH
import dev.vishnuv.realitycheck.market.MadeWith
import dev.vishnuv.realitycheck.market.MarketError
import dev.vishnuv.realitycheck.market.WITHDRAW_FAILED_COPY
import dev.vishnuv.realitycheck.market.canSubmit
import dev.vishnuv.realitycheck.market.liveListingAfter
import dev.vishnuv.realitycheck.market.madeWithFor
import dev.vishnuv.realitycheck.market.marketError
import dev.vishnuv.realitycheck.market.replacesFor
import dev.vishnuv.realitycheck.market.Attempts
import dev.vishnuv.realitycheck.market.DEFAULT_MAX_PER_DAY
import dev.vishnuv.realitycheck.market.DEFAULT_MAX_WAITING
import dev.vishnuv.realitycheck.market.MarketConfig
import dev.vishnuv.realitycheck.market.SubmitProblem
import dev.vishnuv.realitycheck.market.submitProblem
import dev.vishnuv.realitycheck.market.submitProblemText
import dev.vishnuv.realitycheck.util.text
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.ui.builder.KitStyle
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

// How long a submission that can't be read is waited for before Send is allowed: one the server doesn't have yet (an
// upload that failed) reads as unknown for good, and must not block sending again
private const val STATUS_WAIT_MS = 4_000L

// Where a scene's market part stands. canSubmit is null until read; the part shows nothing until then.
// error: the line to show, never the server's words. problem: what stopped a submit, so the sheet can put the line
// by the field it is about. retry: what the line's Try again does, when it has one.
@Immutable
data class SceneMarketState(
    val canSubmit: Boolean? = null,
    val sending: Boolean = false,
    val withdrawing: Boolean = false,
    val error: String? = null,
    val problem: SubmitProblem? = null,
    val retry: MarketRetry? = null,
)

enum class MarketRetry { PUT, TAKE_OUT }

// One local scene's market part: its submission's status, sending it, and taking its listing out. Nothing about the
// scene's words is logged. The view model is keyed by the scene, so each scene starts from its own state.
@HiltViewModel
class SceneMarketViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val market: Market,
    private val packs: PackStore,
    private val ourAi: OurAi,
    private val settings: SettingsRepository,
) : ViewModel() {
    private val localId = MutableStateFlow<String?>(null)
    private val submissionId = MutableStateFlow<String?>(null)

    // The submission's state as the server has it now; null when there is none or it can't be read
    val status: StateFlow<SubmissionState?> = submissionId
        .flatMapLatest { id -> if (id == null) flowOf(null) else market.submission(id) }
        .onEach(::followLiveListing)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _liveListing = MutableStateFlow<String?>(null)
    // The scene's listing that is live now, kept apart from the latest submission (a new revision being checked or
    // refused leaves it live). Taking out and replacing use this one.
    val liveListing: StateFlow<String?> = _liveListing.asStateFlow()

    private val _statusLoaded = MutableStateFlow(false)
    // The submission's status has been read once, or there is no submission; Send waits for it
    val statusLoaded: StateFlow<Boolean> = _statusLoaded.asStateFlow()

    private val _state = MutableStateFlow(SceneMarketState())
    private val attempts = Attempts()
    val state: StateFlow<SceneMarketState> = _state.asStateFlow()

    // The chip under the scene's name (marketChip); null while there is nothing to say
    val chip: StateFlow<MarketChip?> = combine(_state, _statusLoaded, status, _liveListing) { st, loaded, sub, live ->
        marketChip(st.canSubmit, loaded, sub, live)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _putRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_LATEST)
    // Put in the market, asked for from outside the market part (the pet's question, the chip, the Share sheet); the
    // market part answers it exactly as its own button, join first when needed
    val putRequests: SharedFlow<Unit> = _putRequests.asSharedFlow()

    // The listing the chip's "See it" opens: the live one, else the latest submission's
    fun listingToOpen(): String? = _liveListing.value?.takeIf { it.isNotBlank() } ?: status.value?.listingId?.takeIf { it.isNotBlank() }

    fun requestPut() {
        if (_state.value.sending) return
        _putRequests.tryEmit(Unit)
    }

    // What this visit to the scene's page does about the market, decided once when its chip is first known: the pet
    // asks (at most once a day), else the Share button's tip (once ever), else nothing. A store that can't be read
    // asks nothing.
    suspend fun visitAsk(chip: MarketChip, today: String): VisitAsk = try {
        withContext(Dispatchers.IO) {
            when {
                settings.claimMarketAsk(today) { last -> marketAskDue(chip, last, today) } -> VisitAsk.PET
                settings.claimMarketTip { shown -> marketTipDue(chip, shown, asking = false) } -> VisitAsk.TIP
                else -> VisitAsk.NONE
            }
        }
    } catch (e: IOException) {
        Stats.error("market ask not read", e)
        VisitAsk.NONE
    }

    // The scene this part is for; reads its market links once
    fun bind(id: String) {
        if (localId.value == id) return
        localId.value = id
        attempts.next()
        _state.value = SceneMarketState()
        _statusLoaded.value = false
        viewModelScope.launch {
            val (allowed, submitted) = withContext(Dispatchers.IO) { canSubmit(id, market.links) to market.links.submissionFor(id) }
            _liveListing.value = withContext(Dispatchers.IO) { market.links.liveListing(id) }
            submissionId.value = submitted
            _state.update { it.copy(canSubmit = allowed) }
            if (submitted != null) withTimeoutOrNull(STATUS_WAIT_MS) { status.first { it != null } }
            _statusLoaded.value = true
        }
    }

    // A status read from the server: a live one is the scene's live listing, and a withdrawn or removed one ends it
    private suspend fun followLiveListing(read: SubmissionState?) {
        val id = localId.value ?: return
        withContext(Dispatchers.IO) {
            val now = market.links.liveListing(id)
            val next = liveListingAfter(now, read)
            if (next != now) {
                if (next == null) market.links.clearLiveListing(id) else market.links.recordLiveListing(id, next)
            }
            _liveListing.value = next
        }
    }

    // The sheet's start: the name, the idea and the style of the scene, from its job when it has one
    suspend fun draft(): SubmitDraft {
        val id = localId.value ?: throw IllegalStateException("No scene to share")
        return withContext(Dispatchers.IO) {
            val job = ourAi.jobFor(id)?.let { ourAi.sceneJobNow(it) }
            val scene = packs.scene(id)
            SubmitDraft(
                name = (packs.get(id)?.manifest?.name ?: scene?.name).orEmpty().take(MAX_NAME_LENGTH),
                idea = (job?.description?.takeIf { it.isNotBlank() } ?: scene?.about?.description).orEmpty().take(MAX_IDEA_LENGTH),
                style = job?.let { j -> KitStyle.entries.firstOrNull { it.name == j.style } } ?: KitStyle.CARTOON,
            )
        }
    }

    // Sends the scene. onDone runs once the server has it (the sheet closes then); a failure stays on the sheet.
    fun submit(name: String, idea: String, style: KitStyle, onDone: () -> Unit) {
        val id = localId.value ?: return
        if (_state.value.sending) return
        val attempt = attempts.next()
        _state.update { it.copy(sending = true, error = null, problem = null, retry = null) }
        viewModelScope.launch {
            try {
                val (job, madeHere) = withContext(Dispatchers.IO) { ourAi.jobFor(id) to market.links.madeHere(id) }
                val madeWith = madeWithFor(hasJob = job != null, madeHere = madeHere)
                val sent = market.submit(
                    localId = id,
                    name = name.trim(),
                    idea = idea.trim(),
                    style = style,
                    madeWith = madeWith.wire,
                    jobId = job.takeIf { madeWith == MadeWith.OUR_AI },
                    replaces = replacesFor(liveListing.value),
                )
                submissionId.value = sent
                _state.update { it.copy(sending = false) }
                onDone()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Sending stays on until the line is ready, so Send can't be tapped again under a line still coming
                showFailure(e, attempt, sending = false)
            }
        }
    }

    // Takes the live listing out of the market. The status follows from the server.
    fun withdraw() {
        val id = localId.value ?: return
        val listing = liveListing.value ?: return
        if (_state.value.withdrawing) return
        attempts.next()
        _state.update { it.copy(withdrawing = true, error = null, problem = null, retry = null) }
        viewModelScope.launch {
            try {
                market.withdraw(listing)
                forgetLive(id)
                _state.update { it.copy(withdrawing = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A listing that is gone is not live: nothing is left to take out
                if (marketError(e) == MarketError.Gone) forgetLive(id)
                _state.update {
                    it.copy(
                        withdrawing = false,
                        error = if (marketError(e) == MarketError.Offline) CANT_REACH else WITHDRAW_FAILED_COPY,
                        retry = MarketRetry.TAKE_OUT,
                    )
                }
            }
        }
    }

    private suspend fun forgetLive(id: String) {
        withContext(Dispatchers.IO) { market.links.clearLiveListing(id) }
        _liveListing.value = null
    }

    // The submit sheet opens clean: an old failure isn't shown again
    fun clearError() {
        attempts.next()
        _state.update { it.copy(error = null, problem = null, retry = null) }
    }

    // The account couldn't be read before the sheet: said on the card
    fun showOffline() {
        attempts.next()
        _state.update { it.copy(error = CANT_REACH, problem = null, retry = MarketRetry.PUT) }
    }

    // A failure that reached the scene's part from outside (a draft that couldn't be read)
    fun showError(e: Throwable) {
        val attempt = attempts.next()
        viewModelScope.launch { showFailure(e, attempt, sending = null) }
    }

    // The line for a failed submit. The server's words only say which refusal it was; the line is always the app's
    // own. A limit's line says the market's own number, so it waits on config/market first; by then a newer attempt
    // may have started, and the line is dropped. sending: what sending becomes (null leaves it), set either way, as
    // nothing else can start a send while this one is on.
    private suspend fun showFailure(e: Throwable, attempt: Long, sending: Boolean?) {
        val functions = e as? FirebaseFunctionsException
        val problem = submitProblem(marketError(e), functions?.code?.name, functions?.message)
        val retry = if (problem == SubmitProblem.OFFLINE || problem == SubmitProblem.OTHER) MarketRetry.PUT else null
        val config = if (problem == SubmitProblem.WAITING || problem == SubmitProblem.TODAY) readConfig() else null
        val line = context.text(
            submitProblemText(
                problem,
                maxWaiting = config?.maxWaiting ?: DEFAULT_MAX_WAITING,
                maxPerDay = config?.maxPerDay ?: DEFAULT_MAX_PER_DAY,
            ),
        )
        _state.update {
            val now = if (sending == null) it else it.copy(sending = sending)
            if (attempts.isLatest(attempt)) now.copy(error = line, problem = problem, retry = retry) else now
        }
    }

    private suspend fun readConfig(): MarketConfig? = try {
        withTimeoutOrNull(CONFIG_WAIT_MS) { market.config() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
}

private const val CONFIG_WAIT_MS = 3_000L
