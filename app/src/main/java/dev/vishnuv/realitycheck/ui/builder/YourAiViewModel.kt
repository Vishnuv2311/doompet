package dev.vishnuv.realitycheck.ui.builder

import android.content.Context
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.cloud.YOUR_AI_DEFAULT_FRAMES
import dev.vishnuv.realitycheck.market.Listing
import dev.vishnuv.realitycheck.market.MarketLinks
import dev.vishnuv.realitycheck.market.RemixSource
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.overlay.Scenes
import dev.vishnuv.realitycheck.pack.FrameEncoder
import dev.vishnuv.realitycheck.pack.PackRead
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.pack.SceneText
import dev.vishnuv.realitycheck.pack.buildDraftPack
import dev.vishnuv.realitycheck.pack.readSceneText
import dev.vishnuv.realitycheck.scene.SceneRef
import java.io.File
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import dev.vishnuv.realitycheck.stats.StatEvent
import dev.vishnuv.realitycheck.stats.Stats

data class YourAiState(
    val description: String = "",
    val style: KitStyle = KitStyle.CARTOON,
    val frames: Int = YOUR_AI_DEFAULT_FRAMES,
    val pasted: String = "",
    // What the pasted text reads as, worked out off the main thread (setPasted): only for the text it was read from
    val parsedFor: String? = null,
    val parsed: SceneText? = null,
    val images: List<File> = emptyList(),
    val thumbs: Map<File, ImageBitmap> = emptyMap(),
    // The image tapped first, waiting for a second tap to swap with
    val selected: File? = null,
    val saving: Boolean = false,
    // The prompt was copied as it now stands; editing the words, style or count clears it
    val copied: Boolean = false,
    val error: String? = null,
    // The market listing this copy started from, credited on its scene page
    val source: RemixSource? = null,
    // The idea as the listing gave it, to tell whether the user changed it
    val listingIdea: String? = null,
) {
    // Null while a new paste is still being read, so composition never parses it
    val text: SceneText? get() = if (parsedFor == pasted) parsed else null
    val wanted: Int? get() = (text as? SceneText.Ok)?.scene?.frames?.size
    val canSave: Boolean get() = !saving && wanted != null && wanted == images.size
}

// A chat reply is a few KiB; the cap keeps an accidental paste of something huge off the parser
const val MAX_PASTED_CHARS = 256 * 1024

internal fun readPasted(text: String): SceneText? = text.takeIf { it.isNotBlank() }?.let(::readSceneText)

// The state with this text pasted and already read, as setPasted leaves it
internal fun YourAiState.pastedAs(text: String): YourAiState =
    copy(pasted = text, error = null, parsedFor = text, parsed = readPasted(text))

@HiltViewModel
class YourAiViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: PackStore,
    private val inbox: ImageInbox,
    private val links: MarketLinks,
) : ViewModel() {
    private val _state = MutableStateFlow(YourAiState())
    val state = _state.asStateFlow()

    init {
        // Pictures shared in or picked keep the order they came in, until the user swaps them
        viewModelScope.launch {
            inbox.images.collect { files ->
                _state.update { s -> s.copy(images = s.images.filter { it in files } + files.filter { it !in s.images }) }
                files.filter { it !in _state.value.thumbs }.forEach { file ->
                    val thumb = withContext(Dispatchers.IO) {
                        runCatching { decodeThumb(context.contentResolver, Uri.fromFile(file), THUMB_PX).asImageBitmap() }.getOrNull()
                    }
                    if (thumb == null) inbox.discard(file) else _state.update { it.copy(thumbs = it.thumbs + (file to thumb)) }
                }
            }
        }
    }

    fun setDescription(text: String) = _state.update { it.describe(description = text.take(MAX_DESCRIPTION)) }
    fun setStyle(style: KitStyle) = _state.update { it.describe(style = style) }
    fun setFrames(frames: Int) = _state.update { it.describe(frames = frames) }
    fun markCopied() = _state.update { it.copy(copied = true) }
    fun prefill(description: String, style: KitStyle, frames: Int?) =
        _state.update { it.prefilled(description.take(MAX_DESCRIPTION), style, frames) }
    fun fromListing(listing: Listing) = _state.update { it.filledFrom(listing) }
    fun leaveListing() = _state.update { it.leftListing() }
    // The field shows the text at once. Each change is read off the main thread, and a newer change cancels the older read.
    fun setPasted(text: String) {
        val capped = text.take(MAX_PASTED_CHARS)
        _state.update { it.copy(pasted = capped, error = null) }
        parsing?.cancel()
        parsing = viewModelScope.launch {
            val read = withContext(Dispatchers.Default) { readPasted(capped) }
            _state.update { if (it.pasted == capped) it.copy(parsedFor = capped, parsed = read) else it }
        }
    }
    private var parsing: Job? = null

    suspend fun prompt(): String {
        val s = _state.value
        val reference = withContext(Dispatchers.IO) { context.assets.open(FORMAT_ASSET).use { it.readBytes().decodeToString() } }
        return YourAiPrompt.prompt(reference, s.description, s.style, s.frames)
    }

    fun addImages(uris: List<Uri>) {
        viewModelScope.launch {
            val added = inbox.add(uris)
            if (added < uris.size) _state.update { it.copy(error = "Some of those couldn't be used as images") }
        }
    }

    // First tap selects, a tap on another swaps the two, a tap on the same one lets go
    fun tap(file: File) = _state.update { s ->
        val first = s.selected
        when {
            first == null -> s.copy(selected = file)
            first == file -> s.copy(selected = null)
            else -> {
                val a = s.images.indexOf(first)
                val b = s.images.indexOf(file)
                if (a < 0 || b < 0) s.copy(selected = null)
                else s.copy(selected = null, images = s.images.toMutableList().apply { this[a] = file; this[b] = first })
            }
        }
    }

    fun removeSelected() {
        val file = _state.value.selected ?: return
        _state.update { it.copy(selected = null) }
        inbox.discard(file)
    }

    // The pack these pictures make, or a reason in words
    private fun draft(): Result<PackRead.Ok> {
        val s = _state.value
        val json = (s.text as? SceneText.Ok)?.json ?: return Result.failure(Problem("Paste the scene's JSON first."))
        val frames = s.images.mapIndexed { i, file ->
            runCatching { FrameEncoder.webp(context.contentResolver, Uri.fromFile(file), FRAME_PX, QUALITY) }
                .getOrElse { return Result.failure(Problem("Frame ${i + 1} won't open.")) }
        }
        return when (val read = buildDraftPack(json, frames, UUID.randomUUID().toString())) {
            is PackRead.Ok -> Result.success(read)
            is PackRead.Rejected -> Result.failure(Problem("That can't be played: ${read.reason}"))
        }
    }

    fun save(onSaved: (String) -> Unit) {
        if (!_state.value.canSave) return
        _state.update { it.copy(saving = true, error = null) }
        val source = _state.value.source
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                draft().map { read ->
                    store.install(read.pack).localId.also { localId ->
                        // Your AI leaves no job behind, so the phone keeps that it was made here, and from which idea
                        links.recordMadeHere(localId)
                        if (source != null) links.recordSource(localId, source)
                        Stats.log(StatEvent.YourAiSaved(read.pack.scene?.frames?.size ?: 0))
                    }
                }
            }
                .onSuccess { localId ->
                    inbox.clear()
                    _state.value = YourAiState()
                    onSaved(localId)
                }
                .onFailure { e -> _state.update { it.copy(saving = false, error = e.message) } }
        }
    }

    // The scene as it would play, from a throwaway install. Nothing here reaches the scene list.
    suspend fun preview(sizePx: Int): PreparedScene? = withContext(Dispatchers.IO) {
        draft().map { read ->
            val drafts = PackStore(File(context.cacheDir, PREVIEW_DIR).apply { deleteRecursively(); mkdirs() })
            Scenes.prepare(context, SceneRef.Installed(drafts.install(read.pack).localId), sizePx, drafts)
        }.getOrElse { e ->
            _state.update { it.copy(error = e.message) }
            null
        }
    }

    private class Problem(message: String) : Exception(message)

    private companion object {
        const val MAX_DESCRIPTION = 500
        const val THUMB_PX = 96
        const val FORMAT_ASSET = "scene-format.md"
        const val PREVIEW_DIR = "draft_preview"
        // The size and quality of the server's frames
        const val FRAME_PX = 384
        const val QUALITY = 80
    }
}
