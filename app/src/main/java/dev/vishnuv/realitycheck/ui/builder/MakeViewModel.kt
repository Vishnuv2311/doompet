package dev.vishnuv.realitycheck.ui.builder

import android.content.Context
import android.net.Uri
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
import dev.vishnuv.realitycheck.cloud.ResultsWorker
import dev.vishnuv.realitycheck.cloud.SceneJob
import dev.vishnuv.realitycheck.cloud.SceneDeletedException
import dev.vishnuv.realitycheck.cloud.StartFailure
import dev.vishnuv.realitycheck.cloud.startFailure
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.overlay.Scenes
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.scene.SceneRef
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// What to tell the user when the server refused to start a job or a redo
internal fun StartFailure.text(): String = when (this) {
    is StartFailure.PriceChanged -> "The price changed to $credits credits. Tap again to pay that."
    StartFailure.NoCredits -> "No credits left. Buy a pack in Settings."
    StartFailure.Paused -> "Our AI is paused for this account."
    StartFailure.SignedOut -> "Sign in first."
    StartFailure.SceneDeleted -> "That scene was deleted."
    StartFailure.Other -> "Couldn't start. Check your connection and try again."
}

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
    val job: SceneJob? = null,
    // The photo is uploading and the job starting
    val starting: Boolean = false,
    val error: String? = null,
    // The finished scene, on this phone
    val madeLocalId: String? = null,
    val fetchFailed: Boolean = false,
    // The installed scene this one will replace
    val remaking: String? = null,
) {
    // A remade scene keeps its frame count, even one that isn't offered for a new scene
    val stops: List<Int> get() = (serverStops + listOfNotNull(frames)).distinct().sorted()
    val busy: Boolean get() = starting || job?.running == true
    val canMake: Boolean get() =
        signedIn && !busy && frames != null && (description.isNotBlank() || photo != null) && price != null && (credits ?: 0) >= price
}

@HiltViewModel
class MakeViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val account: Account,
    private val ourAi: OurAi,
    private val store: PackStore,
) : ViewModel() {
    private val _state = MutableStateFlow(MakeState())
    val state = _state.asStateFlow()
    val signInReady: Boolean get() = account.signInReady
    private val ids = ClientIds { UUID.randomUUID().toString() }
    private var pricing: Job? = null
    private var watching: Job? = null
    // Asked again each time the builder opens: the admin portal may have changed them
    private var optionsFresh = false

    init {
        viewModelScope.launch { account.credits.collect { credits -> _state.update { it.copy(credits = credits) } } }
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

    // The builder opened, for a new scene or to remake an installed one. This model outlives the screen.
    fun open(remaking: String?) {
        optionsFresh = false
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
        _state.update { MakeState(signedIn = it.signedIn, credits = it.credits, remaking = remaking, serverStops = it.serverStops) }
        if (remaking != null) viewModelScope.launch { prefill(remaking) }
        refreshPrice()
    }

    private suspend fun prefill(localId: String) {
        val job = ourAi.jobFor(localId)?.let { ourAi.sceneJobNow(it) } ?: return
        val style = KitStyle.entries.firstOrNull { it.name == job.style } ?: KitStyle.CARTOON
        _state.update { it.copy(description = job.description, style = style, frames = job.frames, ultra = job.ultra) }
        ourAi.keptPhoto(job.id)?.let { setPhoto(Uri.fromFile(it)) }
        refreshPrice()
    }

    fun setDescription(text: String) = _state.update { it.copy(description = text.take(MAX_DESCRIPTION)) }
    fun setStyle(style: KitStyle) = _state.update { it.copy(style = style) }

    fun setFrames(frames: Int) {
        _state.update { it.copy(frames = frames) }
        refreshPrice()
    }

    fun setUltra(on: Boolean) {
        _state.update { it.copy(ultra = on) }
        refreshPrice()
    }

    fun setPhoto(photo: Uri?) {
        _state.update { it.copy(photo = photo, photoThumb = null, error = null) }
        if (photo == null) return
        viewModelScope.launch {
            val thumb = withContext(Dispatchers.IO) { runCatching { decodeThumb(context.contentResolver, photo, THUMB_PX).asImageBitmap() }.getOrNull() }
            if (thumb == null) _state.update { it.copy(photo = null, error = "Couldn't read that photo") }
            else _state.update { if (it.photo == photo) it.copy(photoThumb = thumb) else it }
        }
    }

    // What's on offer, keeping a frame count already chosen. Empty stops are as good as a failed call: nothing can be made.
    private suspend fun loadOptions() {
        if (optionsFresh && _state.value.frames != null) return
        val options = ourAi.options()
        check(options.frameStops.isNotEmpty()) { "Nothing on offer" }
        optionsFresh = true
        _state.update { it.copy(serverStops = options.frameStops, frames = it.frames ?: options.defaultFrames ?: options.frameStops.first()) }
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

    // activityContext: the sign-in sheet shows over the activity
    fun signIn(activityContext: Context) = viewModelScope.launch {
        runCatching { account.signIn(activityContext) }
            .onFailure { e -> _state.update { it.copy(error = "Couldn't sign in. ${e.message.orEmpty()}".trim()) } }
    }

    fun make() {
        val s = _state.value
        val price = s.price
        val frames = s.frames
        if (!s.canMake || price == null || frames == null) return
        val description = s.description.trim()
        // A failed call may have reached the server: the same request keeps its id, so it can't pay twice
        val jobId = ids.idFor(listOf(description, s.style, frames, s.ultra, price, s.photo, s.remaking))
        _state.update { it.copy(starting = true, error = null, job = null, madeLocalId = null, fetchFailed = false) }
        viewModelScope.launch {
            runCatching { ourAi.startScene(jobId, description, s.style.name, frames, price, s.ultra, s.photo, s.remaking) }
                .onSuccess {
                    ids.succeeded()
                    watch(jobId)
                }
                .onFailure(::failed)
            _state.update { it.copy(starting = false) }
        }
    }

    private fun failed(e: Throwable) {
        val functions = e as? FirebaseFunctionsException
        val failure = if (e is SceneDeletedException) StartFailure.SceneDeleted else startFailure(functions?.code?.name, functions?.details)
        _state.update { it.copy(price = (failure as? StartFailure.PriceChanged)?.credits ?: it.price, error = failure.text()) }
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
        _state.update { it.copy(job = null, madeLocalId = null, fetchFailed = false) }
    }

    // quiet: a job already seen isn't news, so it shows only if it's still running
    private fun watch(jobId: String, quiet: Boolean = false) {
        watching?.cancel()
        watching = viewModelScope.launch {
            var shown = !quiet
            ourAi.sceneJob(jobId).collect { job ->
                shown = shown || job?.running == true
                if (shown) _state.update { it.copy(job = job) }
                if (shown && job?.status == "done") fetch(jobId)
            }
        }
    }

    private suspend fun fetch(jobId: String) {
        runCatching { ourAi.fetchScene(jobId) }
            .onSuccess { _state.update { it.copy(madeLocalId = ourAi.localIdFor(jobId), fetchFailed = false) } }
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
        _state.update { MakeState(signedIn = it.signedIn, credits = it.credits, serverStops = it.serverStops) }
        refreshPrice()
    }

    suspend fun preview(localId: String, sizePx: Int): PreparedScene =
        withContext(Dispatchers.IO) { Scenes.prepare(context, SceneRef.Installed(localId), sizePx, store) }

    private companion object {
        const val MAX_DESCRIPTION = 500
        const val THUMB_PX = 240
    }
}
