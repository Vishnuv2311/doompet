package dev.vishnuv.realitycheck.ui.builder

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str
import android.content.Context
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.functions.FirebaseFunctionsException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.cloud.Account
import dev.vishnuv.realitycheck.cloud.ClientIds
import dev.vishnuv.realitycheck.cloud.OurAi
import dev.vishnuv.realitycheck.cloud.SceneJob
import dev.vishnuv.realitycheck.cloud.StartFailure
import dev.vishnuv.realitycheck.cloud.redoArrived
import dev.vishnuv.realitycheck.cloud.startFailure
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.overlay.SceneArt
import dev.vishnuv.realitycheck.overlay.Scenes
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.scene.SceneRef
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class RedoUiState(
    val localId: String? = null,
    val name: String = "",
    // How many frames the first fix of a sheet scene covers for free; 0 when the server doesn't say
    val freeFixFrames: Int = 0,
    val rows: List<ClipRow> = emptyList(),
    // Small enough that up to 300 fit in memory; shared by every row that shows a frame
    val thumbs: Map<Int, ImageBitmap> = emptyMap(),
    val selected: Set<Int> = emptySet(),
    val note: String = "",
    val price: Int? = null,
    val priceFailed: Boolean = false,
    val wholePrice: Int? = null,
    val credits: Int? = null,
    val job: SceneJob? = null,
    val starting: Boolean = false,
    // Why the fix didn't start, or can't be had here at all
    val error: ProblemCopy? = null,
    // This phone didn't make the scene, so nothing here can fix it: OK leaves
    val notHere: Boolean = false,
    // The new revision is on this phone
    val fixed: Boolean = false,
    val fetchFailed: Boolean = false,
) {
    val busy: Boolean get() = starting || job?.redo?.running == true
    val canRemake: Boolean get() = action == RedoAction.REMAKE
}

// Opening the scene this model already shows, and is following, changes nothing
internal fun alreadyOpen(shownId: String?, localId: String, watching: Boolean): Boolean = shownId == localId && watching

// What the big button does: nothing yet (PICK, WAIT) or the remake, or open the shop when the balance is short
enum class RedoAction { PICK, WAIT, REMAKE, SHOP }

val RedoUiState.action: RedoAction
    get() {
        val price = price
        val credits = credits
        return when {
            busy -> RedoAction.WAIT
            selected.isEmpty() -> RedoAction.PICK
            price == null -> RedoAction.WAIT
            price == 0 -> RedoAction.REMAKE
            credits == null -> RedoAction.WAIT
            credits >= price -> RedoAction.REMAKE
            else -> RedoAction.SHOP
        }
    }

@HiltViewModel
class RedoViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    account: Account,
    private val ourAi: OurAi,
    private val store: PackStore,
) : ViewModel() {
    private val _state = MutableStateFlow(RedoUiState())
    val state = _state.asStateFlow()
    private val ids = ClientIds { UUID.randomUUID().toString() }
    private var pricing: Job? = null
    private var watching: Job? = null

    init {
        viewModelScope.launch { account.credits.collect { credits -> _state.update { it.copy(credits = credits) } } }
    }

    fun open(localId: String) {
        // The screen asks again when the activity is recreated (rotation): what was chosen and typed stays
        if (alreadyOpen(_state.value.localId, localId, watching?.isActive == true)) return
        watching?.cancel()
        _state.update { RedoUiState(localId = localId, credits = it.credits) }
        viewModelScope.launch { load(localId) }
        // Read once; a server without the field, or no network, shows no free note
        viewModelScope.launch {
            runCatching { ourAi.options() }.onSuccess { o -> _state.update { it.copy(freeFixFrames = o.freeFixFrames) } }
        }
        val jobId = ourAi.jobFor(localId)
        if (jobId == null) {
            _state.update { it.copy(error = ProblemCopy(null, str(R.string.redo_here), ProblemAction.OK), notHere = true) }
            return
        }
        watching = viewModelScope.launch {
            var revision: Int? = null
            ourAi.sceneJob(jobId).collect { job ->
                _state.update { it.copy(job = job) }
                if (job == null) return@collect
                if (_state.value.wholePrice == null) quoteWhole(job.frames, job.ultra)
                // Frames picked before the job arrived have no price yet: a redo's depends on its scene
                if (_state.value.selected.isNotEmpty() && _state.value.price == null && pricing?.isActive != true) refreshPrice()
                if (redoArrived(revision, job, ourAi.needsFetch(job))) fetch(job, localId)
                revision = job.revision
            }
        }
    }

    private suspend fun load(localId: String) {
        val loaded = withContext(Dispatchers.IO) {
            val scene = store.scene(localId) ?: return@withContext null
            val decoded = scene.frames.withIndex().mapNotNull { (i, name) ->
                val file = store.file(localId, name) ?: return@mapNotNull null
                runCatching { i to SceneArt.decodeBytes(file.readBytes(), THUMB_PX).asImageBitmap() }.getOrNull()
            }.toMap()
            Triple(scene.name, clipRows(scene), decoded)
        }
        val (name, rows, thumbs) = loaded ?: Triple("", emptyList(), emptyMap())
        _state.update { it.copy(name = name, rows = rows, thumbs = thumbs) }
    }

    private suspend fun fetch(job: SceneJob, localId: String) {
        runCatching { ourAi.fetchScene(job.id) }
            .onSuccess {
                load(localId)
                _state.update { it.copy(fixed = true, fetchFailed = false) }
            }
            .onFailure { _state.update { it.copy(fetchFailed = true) } }
    }

    fun retryFetch() {
        val s = _state.value
        val job = s.job ?: return
        val localId = s.localId ?: return
        viewModelScope.launch { fetch(job, localId) }
    }

    private fun quoteWhole(frames: Int, ultra: Boolean) {
        viewModelScope.launch {
            runCatching { ourAi.quote(frames, redo = false, ultra = ultra) }.onSuccess { price -> _state.update { it.copy(wholePrice = price) } }
        }
    }

    fun toggle(frame: Int) {
        _state.update { it.copy(selected = if (frame in it.selected) it.selected - frame else it.selected + frame, fixed = false) }
        refreshPrice()
    }

    fun setNote(note: String) = _state.update { it.copy(note = note.take(MAX_NOTE)) }

    fun dismissError() = _state.update { it.copy(error = null) }

    // The fix failed: the same frames are picked again, priced, and wait for a tap on Remake
    fun retryRedo() {
        val frames = _state.value.job?.redo?.frames.orEmpty().toSet()
        if (frames.isEmpty()) return
        _state.update { it.copy(selected = frames, fixed = false, error = null) }
        refreshPrice()
    }

    // The last question wins: an older answer for another selection is dropped with its coroutine
    fun refreshPrice() {
        pricing?.cancel()
        _state.update { it.copy(price = null, priceFailed = false) }
        val count = _state.value.selected.size
        val jobId = _state.value.job?.id
        if (count == 0 || jobId == null) return
        pricing = viewModelScope.launch {
            runCatching { ourAi.quote(count, redo = true, jobId = jobId) }
                .onSuccess { price -> _state.update { it.copy(price = price) } }
                .onFailure { _state.update { it.copy(priceFailed = true) } }
        }
    }

    fun remake() {
        val s = _state.value
        val price = s.price
        val jobId = s.job?.id
        if (!s.canRemake || price == null || jobId == null) return
        val frames = s.selected.sorted()
        val note = s.note.trim().ifEmpty { null }
        // A failed call may have reached the server: the same request keeps its id, so it can't pay twice
        val redoId = ids.idFor(listOf(jobId, frames, note, price))
        _state.update { it.copy(starting = true, error = null, fixed = false) }
        viewModelScope.launch {
            runCatching { ourAi.startRedo(jobId, redoId, frames, note, price) }
                .onSuccess {
                    ids.succeeded()
                    _state.update { it.copy(selected = emptySet(), note = "", price = null) }
                }
                .onFailure { e ->
                    val functions = e as? FirebaseFunctionsException
                    val failure = startFailure(functions?.code?.name, functions?.details, functions?.message, offline = isOffline(e))
                    _state.update {
                        it.copy(price = (failure as? StartFailure.PriceChanged)?.credits ?: it.price, error = redoStartProblem(failure))
                    }
                }
            _state.update { it.copy(starting = false) }
        }
    }

    suspend fun preview(sizePx: Int): PreparedScene? {
        val localId = _state.value.localId ?: return null
        return withContext(Dispatchers.IO) { Scenes.prepare(context, SceneRef.Installed(localId), sizePx, store) }
    }

    private companion object {
        const val MAX_NOTE = 200
        const val THUMB_PX = 96
    }
}
