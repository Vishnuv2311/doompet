package dev.vishnuv.realitycheck.ui.builder

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.market.Listing
import dev.vishnuv.realitycheck.market.MarketLinks
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.overlay.Scenes
import dev.vishnuv.realitycheck.pack.Argb
import dev.vishnuv.realitycheck.pack.Cut
import dev.vishnuv.realitycheck.pack.PackRead
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.pack.SET_PICTURES
import dev.vishnuv.realitycheck.pack.SceneSize
import dev.vishnuv.realitycheck.pack.SceneText
import dev.vishnuv.realitycheck.pack.SheetCutter
import dev.vishnuv.realitycheck.pack.buildDraftPack
import dev.vishnuv.realitycheck.pack.plainScene
import dev.vishnuv.realitycheck.pack.readSceneText
import dev.vishnuv.realitycheck.pack.sceneNameFrom
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.scene.frames.SceneFile
import dev.vishnuv.realitycheck.scene.frames.sceneJson
import dev.vishnuv.realitycheck.stats.StatEvent
import dev.vishnuv.realitycheck.stats.Stats
import dev.vishnuv.realitycheck.util.str
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class YourAiViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: PackStore,
    private val inbox: ImageInbox,
    private val links: MarketLinks,
) : ViewModel() {
    private val _state = MutableStateFlow(YourAiState())
    val state = _state.asStateFlow()

    // The cut frames as WebP, by DraftFrame id. Bytes stay out of the state.
    private var frameBytes: Map<Int, ByteArray> = emptyMap()
    private var cutting: Job? = null

    init {
        // Whatever arrives (picked, pasted, shared in, out of a zip) is cut again as a whole, in arrival order
        viewModelScope.launch {
            combine(inbox.images, inbox.plan) { files, plan -> files to plan }.collect { (files, plan) ->
                _state.update { s ->
                    s.copy(
                        images = files,
                        plan = plan,
                        thumbs = s.thumbs.filterKeys { it in files },
                        page = if (files.isNotEmpty() && s.page == YourAiPage.DESCRIBE) YourAiPage.ADD else s.page,
                    )
                }
                thumbsFor(files)
                recut()
            }
        }
    }

    fun setDescription(text: String) = _state.update { it.describe(description = text.take(MAX_DESCRIPTION)) }
    fun setLook(look: YourAiLook) = _state.update { it.describe(look = look) }
    fun setSize(size: SceneSize) = _state.update { it.describe(size = size) }
    fun setDelivery(delivery: Delivery) = _state.update { it.describe(delivery = delivery) }
    fun prefill(description: String, style: KitStyle) = _state.update { it.prefilled(description.take(MAX_DESCRIPTION), style) }
    fun fromListing(listing: Listing) = _state.update { it.filledFrom(listing) }
    fun leaveListing() = _state.update { it.leftListing() }
    fun back() = _state.update { it.back() }
    fun toAdd() = _state.update { it.copy(page = YourAiPage.ADD) }
    fun toCheck() = _state.update { if (it.frames.isNotEmpty()) it.copy(page = YourAiPage.CHECK) else it }
    fun tapFrame(id: Int) = _state.update { it.tapFrame(id) }

    fun message(): String = _state.value.let { YourAiMessage.build(it.description, it.look, it.size, it.delivery) }

    fun sent() = _state.update { it.copy(page = YourAiPage.ADD) }

    fun addImages(uris: List<android.net.Uri>) {
        viewModelScope.launch {
            val added = inbox.add(uris)
            if (added == 0) _state.update { it.copy(error = notPicturesProblem()) }
            else _state.update { it.copy(error = null) }
        }
    }

    fun removeAll() {
        cutting?.cancel()
        inbox.clear()
        frameBytes = emptyMap()
        _state.update { it.copy(frames = emptyList(), problem = null, selected = null, cutting = false, error = null) }
    }

    // Takes out the one picture a problem names (from 1); the rest are cut again
    fun removePicture(picture: Int) {
        val file = _state.value.images.getOrNull(picture - 1) ?: return
        inbox.discard(file)
    }

    // The scene won't play: everything goes, back to sending the words to the AI
    fun startOver() {
        removeAll()
        _state.update { it.copy(page = YourAiPage.DESCRIBE) }
    }

    fun dismissError() = _state.update { it.copy(error = null) }

    private suspend fun thumbsFor(files: List<File>) {
        files.filter { it !in _state.value.thumbs }.forEach { file ->
            val thumb = withContext(Dispatchers.IO) {
                runCatching { decodeThumb(context.contentResolver, android.net.Uri.fromFile(file), THUMB_PX).asImageBitmap() }.getOrNull()
            }
            if (thumb != null) _state.update { it.copy(thumbs = it.thumbs + (file to thumb)) }
        }
    }

    // Works out what was added and cuts it into frames, off the main thread. A newer arrival cancels the older cut.
    private fun recut() {
        cutting?.cancel()
        val s = _state.value
        val planScene = s.plan?.let { readSceneText(it) as? SceneText.Ok }
        val added = readAdded(s.images.size, planScene?.scene?.frames?.size)
        frameBytes = emptyMap()
        when (added) {
            Added.Nothing -> { _state.update { it.copy(frames = emptyList(), problem = null, cutting = false) }; return }
            is Added.Wrong -> {
                _state.update { it.copy(frames = emptyList(), problem = addedProblem(added, planBroken = s.plan != null && planScene == null, size = s.size), cutting = false) }
                return
            }
            else -> Unit
        }
        _state.update { it.copy(frames = emptyList(), problem = null, cutting = true, selected = null) }
        val files = s.images
        cutting = viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                // The pictures are kept on disk and cut again at every open of the builder, so one the cutter can't
                // take (or too many for memory) must end as a problem with Remove, never as a crash that comes back
                try {
                    val maxPx = if (added is Added.Sets) SHEET_PX else PICTURE_PX
                    val pictures = files.mapIndexed { i, f -> readArgb(f, maxPx) ?: return@withContext Result.failure<Cut.Ok>(Problem(wontOpenProblem(i + 1))) }
                    when (val cut = when (added) {
                        is Added.Sets -> SheetCutter.fromSheets(pictures)
                        is Added.Singles -> SheetCutter.fromPictures(pictures)
                        else -> SheetCutter.backgroundsOnly(pictures)
                    }) {
                        is Cut.Ok -> Result.success(cut)
                        is Cut.Bad -> Result.failure(Problem(cutProblem(cut.problem)))
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Stats.error("pictures not cut", e)
                    Result.failure(Problem(wontOpenProblem(1)))
                } catch (_: OutOfMemoryError) {
                    Result.failure(Problem(wontOpenProblem(1)))
                }
            }
            result.onSuccess { cut ->
                val encoded = withContext(Dispatchers.Default) { cut.frames.map { encode(it) } }
                frameBytes = encoded.mapIndexed { i, e -> i to e.first }.toMap()
                _state.update {
                    it.copy(
                        frames = encoded.mapIndexed { i, e -> DraftFrame(i, e.second) },
                        custom = added is Added.Planned,
                        cutting = false,
                        page = if (it.page == YourAiPage.ADD) YourAiPage.CHECK else it.page,
                    )
                }
            }.onFailure { e -> _state.update { it.copy(problem = (e as? Problem)?.problem, cutting = false) } }
        }
    }

    // The pack these frames make, or why not in words a person can act on (never the reader's own)
    private fun draft(): Result<PackRead.Ok> {
        val s = _state.value
        val bytes = s.frames.map { frameBytes[it.id] ?: return Result.failure(DraftFailed(draftProblem(null, s.frames.size))) }
        val scene = if (s.custom) {
            (s.plan?.let { readSceneText(it) } as? SceneText.Ok) ?: return Result.failure(DraftFailed(draftProblem(null, bytes.size)))
        } else {
            val size = if (bytes.size == SceneSize.MORE.frames) SceneSize.MORE else SceneSize.NORMAL
            val plain = plainScene(sceneNameFrom(s.description, str(R.string.your_ai_my_scene)), size)
            SceneText.Ok(sceneJson.encodeToString(SceneFile.serializer(), plain), plain)
        }
        return when (val read = buildDraftPack(scene.json, bytes, UUID.randomUUID().toString())) {
            is PackRead.Ok -> Result.success(read)
            is PackRead.Rejected -> Result.failure(DraftFailed(draftProblem(scene.scene.frames.size, bytes.size)))
        }
    }

    // What a failed save or preview tells the person
    private fun draftError(e: Throwable): ProblemCopy = (e as? DraftFailed)?.problem ?: ProblemCopy(null, str(R.string.scene_not_saved), ProblemAction.TRY_AGAIN)

    fun save(onSaved: (String) -> Unit) {
        if (!_state.value.canSave) return
        _state.update { it.copy(saving = true, error = null) }
        val source = _state.value.source
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                // An install that throws (a full disk) is a failed save, not a crash
                draft().mapCatching { read ->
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
                    frameBytes = emptyMap()
                    _state.value = YourAiState()
                    onSaved(localId)
                }
                .onFailure { e ->
                    if (e is CancellationException) throw e
                    _state.update { it.copy(saving = false, error = draftError(e)) }
                }
        }
    }

    // The scene as it would play, from a throwaway install. Nothing here reaches the scene list.
    suspend fun preview(sizePx: Int): PreparedScene? = withContext(Dispatchers.IO) {
        draft().mapCatching { read ->
            val drafts = PackStore(File(context.cacheDir, PREVIEW_DIR).apply { deleteRecursively(); mkdirs() })
            Scenes.prepare(context, SceneRef.Installed(drafts.install(read.pack).localId), sizePx, drafts)
        }.getOrElse { e ->
            if (e is CancellationException) throw e
            // A preview that can't be built says why under Save; the preview itself says only that it won't play
            if (e is DraftFailed) _state.update { it.copy(error = e.problem) }
            null
        }
    }

    private class Problem(val problem: AddProblem) : Exception()
    private class DraftFailed(val problem: ProblemCopy) : Exception()

    private companion object {
        const val MAX_DESCRIPTION = 500
        const val THUMB_PX = 96
        const val FRAME_THUMB_PX = 160
        // A picture of 9 is read big enough that each cell keeps the frame size; a single picture needs less
        const val SHEET_PX = 1536
        const val PICTURE_PX = 768
        const val PREVIEW_DIR = "draft_preview"
        // The size and quality of the server's frames
        const val FRAME_PX = 384
        const val QUALITY = 80
    }

    // A picture's pixels, downsampled on decode to at most maxPx a side
    private fun readArgb(file: File, maxPx: Int): Argb? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxPx) sample *= 2
        val decoded = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val scale = maxPx.toFloat() / maxOf(decoded.width, decoded.height)
        val bitmap = if (scale < 1f) Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt(), (decoded.height * scale).toInt(), true) else decoded
        val px = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(px, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        Argb(bitmap.width, bitmap.height, px).also {
            if (bitmap !== decoded) decoded.recycle()
            bitmap.recycle()
        }
    }.getOrNull()

    // A frame as the WebP a pack holds, and its thumbnail
    private fun encode(frame: Argb): Pair<ByteArray, androidx.compose.ui.graphics.ImageBitmap> {
        val full = Bitmap.createBitmap(frame.px, frame.w, frame.h, Bitmap.Config.ARGB_8888)
        val scale = minOf(1f, FRAME_PX.toFloat() / maxOf(frame.w, frame.h))
        val sized = if (scale < 1f) Bitmap.createScaledBitmap(full, (frame.w * scale).toInt().coerceAtLeast(1), (frame.h * scale).toInt().coerceAtLeast(1), true) else full
        val out = ByteArrayOutputStream()
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY
        else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
        sized.compress(format, QUALITY, out)
        val thumbScale = FRAME_THUMB_PX.toFloat() / maxOf(sized.width, sized.height)
        val thumb = Bitmap.createScaledBitmap(sized, (sized.width * thumbScale).toInt().coerceAtLeast(1), (sized.height * thumbScale).toInt().coerceAtLeast(1), true)
        // At the thumbnail's size already, createScaledBitmap hands back its source: never recycle what the thumb is
        if (sized !== full && sized !== thumb) sized.recycle()
        if (full !== thumb) full.recycle()
        return out.toByteArray() to thumb.asImageBitmap()
    }
}

// What a frame shows in DoomPet's own plan, for its label on the Check page
fun roleOf(index: Int): dev.vishnuv.realitycheck.pack.Cell = dev.vishnuv.realitycheck.pack.Cell.entries[index % SET_PICTURES]
