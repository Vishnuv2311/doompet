package dev.vishnuv.realitycheck.ui.market

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.functions.FirebaseFunctionsException
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vishnuv.realitycheck.cloud.Market
import dev.vishnuv.realitycheck.cloud.OurAi
import dev.vishnuv.realitycheck.cloud.SubmissionState
import dev.vishnuv.realitycheck.market.MAX_IDEA_LENGTH
import dev.vishnuv.realitycheck.market.MAX_NAME_LENGTH
import dev.vishnuv.realitycheck.market.MadeWith
import dev.vishnuv.realitycheck.market.MarketError
import dev.vishnuv.realitycheck.market.canSubmit
import dev.vishnuv.realitycheck.market.liveListingAfter
import dev.vishnuv.realitycheck.market.madeWithFor
import dev.vishnuv.realitycheck.market.marketError
import dev.vishnuv.realitycheck.market.replacesFor
import dev.vishnuv.realitycheck.market.submitProblemText
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.ui.builder.KitStyle
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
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

private const val WITHDRAW_FAILED = "Couldn't take it out. Try again."

// How long a submission that can't be read is waited for before Send is allowed: one the server doesn't have yet (an
// upload that failed) reads as unknown for good, and must not block sending again
private const val STATUS_WAIT_MS = 4_000L

// Where a scene's market part stands. canSubmit is null until read; the part shows nothing until then.
@Immutable
data class SceneMarketState(
    val canSubmit: Boolean? = null,
    val sending: Boolean = false,
    val withdrawing: Boolean = false,
    val error: String? = null,
)

// One local scene's market part: its submission's status, sending it, and taking its listing out. Nothing about the
// scene's words is logged. The view model is keyed by the scene, so each scene starts from its own state.
@HiltViewModel
class SceneMarketViewModel @Inject constructor(
    private val market: Market,
    private val packs: PackStore,
    private val ourAi: OurAi,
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
    val state: StateFlow<SceneMarketState> = _state.asStateFlow()

    // The scene this part is for; reads its market links once
    fun bind(id: String) {
        if (localId.value == id) return
        localId.value = id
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
        _state.update { it.copy(sending = true, error = null) }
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
                showError(e, sending = false)
            }
        }
    }

    // Takes the live listing out of the market. The status follows from the server.
    fun withdraw() {
        val id = localId.value ?: return
        val listing = liveListing.value ?: return
        if (_state.value.withdrawing) return
        _state.update { it.copy(withdrawing = true, error = null) }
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
                    it.copy(withdrawing = false, error = if (marketError(e) == MarketError.Offline) CANT_REACH else WITHDRAW_FAILED)
                }
            }
        }
    }

    private suspend fun forgetLive(id: String) {
        withContext(Dispatchers.IO) { market.links.clearLiveListing(id) }
        _liveListing.value = null
    }

    // The submit sheet opens clean: an old failure isn't shown again
    fun clearError() = _state.update { it.copy(error = null) }

    // The account couldn't be read before the sheet: said on the card
    fun showOffline() = _state.update { it.copy(error = CANT_REACH) }

    // A failure reached the scene's part from outside (a draft that couldn't be read)
    fun showError(e: Throwable, sending: Boolean = _state.value.sending) {
        val server = (e as? FirebaseFunctionsException)?.message
        _state.update { it.copy(sending = sending, error = submitProblemText(marketError(e), server)) }
    }
}
