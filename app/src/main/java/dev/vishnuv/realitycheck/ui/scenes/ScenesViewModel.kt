package dev.vishnuv.realitycheck.ui.scenes

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str
import android.content.Context
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.cloud.Market
import dev.vishnuv.realitycheck.cloud.OurAi
import dev.vishnuv.realitycheck.cloud.SceneJob
import dev.vishnuv.realitycheck.data.SettingsRepository
import dev.vishnuv.realitycheck.market.MarketLinks
import dev.vishnuv.realitycheck.market.credit
import dev.vishnuv.realitycheck.market.deleteTakingOut
import dev.vishnuv.realitycheck.market.marketError
import dev.vishnuv.realitycheck.overlay.CAR_STAGES
import dev.vishnuv.realitycheck.overlay.FrameRange
import dev.vishnuv.realitycheck.overlay.FrameScenes
import dev.vishnuv.realitycheck.overlay.PET_MARKERS
import dev.vishnuv.realitycheck.overlay.SceneArt
import dev.vishnuv.realitycheck.overlay.SceneChoice
import dev.vishnuv.realitycheck.overlay.SceneStill
import dev.vishnuv.realitycheck.overlay.frameRange
import dev.vishnuv.realitycheck.overlay.StillKind
import dev.vishnuv.realitycheck.overlay.stillIndex
import dev.vishnuv.realitycheck.overlay.stillKindFor
import dev.vishnuv.realitycheck.pack.InstalledPack
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.scene.frames.ParsedScene
import dev.vishnuv.realitycheck.scene.frames.SceneFile
import dev.vishnuv.realitycheck.scene.frames.parseScene
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

// The scene being made, as the carousel shows it before it is a scene
data class JobCard(
    val jobId: String,
    val framesDone: Int,
    val framesTotal: Int,
    val photo: ImageBitmap?,
    val words: String,
)

// What the Scenes screen needs beyond the lists it is given: the facts about each installed scene, the scene being
// made, and each scene's still at today's count.
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ScenesViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: PackStore,
    private val ourAi: OurAi,
    private val settings: SettingsRepository,
    private val marketLinks: MarketLinks,
    private val market: Market,
) : ViewModel() {
    private val _facts = MutableStateFlow<Map<String, SceneFacts>>(emptyMap())
    val facts: StateFlow<Map<String, SceneFacts>> = _facts.asStateFlow()
    private val loading = Mutex()

    // "Idea from {name} by @handle" for a scene made from a market listing; null for any other
    suspend fun credit(localId: String): String? = withContext(Dispatchers.IO) { marketLinks.sourceOf(localId)?.credit }

    // Whether the scene is in the market now: deleting it takes it out too, and the confirm says so
    suspend fun isListed(localId: String): Boolean = withContext(Dispatchers.IO) { marketLinks.liveListing(localId) } != null

    // Runs delete once the scene's live listing (read again now) is out of the market. Returns the market's line
    // when it couldn't be taken out, and the scene then stays.
    suspend fun deleteScene(localId: String, delete: () -> Unit): String? =
        deleteTakingOut(withContext(Dispatchers.IO) { marketLinks.liveListing(localId) }, market::withdraw, ::marketError) { delete() }

    // Reads the job of each scene that has no facts yet; going back and forth costs no reads
    fun load(packs: List<InstalledPack>) {
        viewModelScope.launch {
            loading.withLock {
                val ids = packs.map { it.localId }
                val known = _facts.value.filterKeys { it in ids }
                val now = System.currentTimeMillis()
                val fresh = ids.filter { it !in known }.map { async { readFacts(it, now) } }.awaitAll()
                _facts.value = known + fresh.associateBy { it.localId }
            }
        }
    }

    // Reads one scene's facts again: its link, job or remake may have changed since load (the screen calls this on
    // resume, and the model does when a scene's files are replaced)
    fun refreshFacts(localId: String) {
        viewModelScope.launch {
            loading.withLock {
                if (localId !in _facts.value) return@withLock
                val fresh = readFacts(localId, System.currentTimeMillis())
                _facts.update { if (localId in it) it + (localId to fresh) else it }
            }
        }
    }

    private suspend fun readFacts(localId: String, now: Long): SceneFacts {
        val jobId = ourAi.jobFor(localId)
        val job = jobId?.let { ourAi.sceneJobNow(it) }
        return sceneFacts(localId, job, linked = jobId != null, remakeRunning = ourAi.remakeFor(localId) != null, nowMillis = now)
    }

    // Whether a whole remake of this scene is really running now. A remake that failed is still linked (facts count
    // it), but deleting the scene loses nothing then, so the delete confirm only names one that is running.
    // Null: it can't be told (the job couldn't be read).
    suspend fun remakeIsRunning(localId: String): Boolean? {
        val jobId = ourAi.remakeFor(localId) ?: return false
        return ourAi.sceneJobNow(jobId)?.running
    }

    // The last job this phone started, while it runs
    private val lastJob = MutableStateFlow(ourAi.lastSceneId)
    private var photoOf: Pair<String, ImageBitmap?>? = null

    val making: StateFlow<JobCard?> = lastJob.flatMapLatest { jobId ->
        if (jobId == null) flowOf(null) else ourAi.sceneJob(jobId).map { job -> job?.takeIf { it.running }?.let { card(it) } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // A scene may have been started since this screen was last open
    fun refreshMaking() {
        lastJob.value = ourAi.lastSceneId
    }

    private suspend fun card(job: SceneJob): JobCard {
        val kept = photoOf
        val photo = if (kept != null && kept.first == job.id) kept.second else withContext(Dispatchers.IO) {
            ourAi.keptPhoto(job.id)?.let { file -> runCatching { SceneArt.decodeFile(file, PHOTO_PX).asImageBitmap() }.getOrNull() }
        }.also { photoOf = job.id to it }
        return JobCard(job.id, job.framesDone, job.framesTotal, photo, job.description)
    }

    // Stills are decoded one at a time, so two pet atlases are never in memory at once (SceneStill holds a
    // process-wide lock for them too, since other screens decode as well).
    private val decoding = Mutex()
    // Guards the stills, the scene files, the edition and the generation; never held while decoding
    private val known = Any()
    // The last few stills drawn, by "scene|index|size|edition"
    private val stills = object : LinkedHashMap<String, ImageBitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>) = size > STILLS_KEPT
    }
    // The last still each scene was shown with, by "scene|size", for peekStill
    private val lastShown = object : LinkedHashMap<String, ImageBitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>) = size > STILLS_KEPT
    }
    // A frame scene's file is read once, for its stage count; null is a scene that won't read
    private val sceneFiles = HashMap<String, SceneFile?>()
    // Which files the scenes have; part of every key, so a still from before a replacement can't be found
    private var edition = 0
    // Goes up whenever what is known is let go; a decode that began before can't store its result
    @Volatile private var generation = 0

    // The scene's still at today's count, or null on any failure. The cache is keyed on the kind that was
    // drawn, not on the kind asked for: a broken pack draws the cat, whose stages are not the pack's. A still that
    // fell back to the cat isn't kept, since the failure may not last.
    suspend fun still(ref: SceneRef, count: Int, limit: Int, sizePx: Int): ImageBitmap? = try {
        withContext(Dispatchers.Default) {
            cached(ref, count, limit, sizePx) ?: run {
                val began = generation
                val shown = settings.framesShown(ref)
                decoding.withLock {
                    // Another card may have drawn it while this one waited
                    cached(ref, count, limit, sizePx) ?: draw(ref, count, limit, sizePx, shown, began)
                }
            }
        }?.also { bitmap -> synchronized(known) { lastShown["${ref.encode()}|$sizePx"] = bitmap } }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    // The still last drawn for a scene at a size, without waiting: what a card shows while still() answers
    fun peekStill(ref: SceneRef, sizePx: Int): ImageBitmap? = synchronized(known) { lastShown["${ref.encode()}|$sizePx"] }

    private fun cached(ref: SceneRef, count: Int, limit: Int, sizePx: Int): ImageBitmap? {
        val encoded = ref.encode()
        val scene = sceneFile(ref, encoded)
        return synchronized(known) { stills[keyOf(encoded, kindOf(ref, scene), scene, count, limit, sizePx)] }
    }

    private fun draw(ref: SceneRef, count: Int, limit: Int, sizePx: Int, shown: Int?, began: Int): ImageBitmap? {
        val encoded = ref.encode()
        val scene = sceneFile(ref, encoded)
        val kind = kindOf(ref, scene)
        val index = stillIndex(kind, scene.takeIf { kind == StillKind.FRAMES }, count, limit)
        val drawn = SceneStill.render(context, ref, store, sizePx, stages = setOf(index), framesShown = shown)
        val bitmap = drawn.at(count, limit)?.asImageBitmap() ?: return null
        synchronized(known) {
            if (drawn.kind == kind && generation == began) stills[keyOf(encoded, drawn.kind, drawn.scene, count, limit, sizePx)] = bitmap
        }
        return bitmap
    }

    // What the scene should draw: its own kind, or the cat when its pack or file is gone
    private fun kindOf(ref: SceneRef, scene: SceneFile?): StillKind {
        val kind = stillKindFor(ref, packExists = ref !is SceneRef.Installed || scene != null)
        return if (kind == StillKind.FRAMES && scene == null) StillKind.PET else kind
    }

    private fun keyOf(encoded: String, kind: StillKind, scene: SceneFile?, count: Int, limit: Int, sizePx: Int) =
        str(R.string.scenes_view_model_text, encoded, stillIndex(kind, scene.takeIf { kind == StillKind.FRAMES }, count, limit), sizePx, edition)

    private fun sceneFile(ref: SceneRef, encoded: String): SceneFile? {
        if (ref is SceneRef.BuiltIn && SceneChoice.from(ref).frames == null) return null
        val began: Int
        synchronized(known) {
            if (sceneFiles.containsKey(encoded)) return sceneFiles[encoded]
            began = generation
        }
        val read = when (ref) {
            is SceneRef.Installed -> store.scene(ref.localId)
            is SceneRef.Lab -> runCatching {
                val text = context.assets.open("scenes/${ref.id}/scene.json").bufferedReader().use { it.readText() }
                (parseScene(text) as? ParsedScene.Ok)?.scene
            }.getOrNull()
            is SceneRef.BuiltIn -> SceneChoice.from(ref).frames?.let { FrameScenes.builtInFile(context, it) }
        }
        synchronized(known) { if (generation == began) sceneFiles[encoded] = read }
        return read
    }

    // The scene's saved "Frames shown" (null: all of them)
    suspend fun framesShown(ref: SceneRef): Int? = settings.framesShown(ref)

    // done: runs once it is saved, so a stage built then plays the new value
    fun setFramesShown(ref: SceneRef, frames: Int?, done: () -> Unit = {}) {
        viewModelScope.launch {
            forget(ref)
            settings.setFramesShown(ref, frames)
            // A card may have drawn with the old value while it was being saved
            forget(ref)
            done()
        }
    }

    // The frames a built-in frame scene (the baby) can show; null for the others
    suspend fun builtInRange(ref: SceneRef.BuiltIn): FrameRange? =
        withContext(Dispatchers.IO) { sceneFile(ref, ref.encode())?.frameRange() }

    // Where a scene's stages start, as fractions of the daily limit: the ticks on its day
    suspend fun stageStarts(ref: SceneRef): List<Float> = withContext(Dispatchers.IO) {
        val scene = sceneFile(ref, ref.encode())
        when (kindOf(ref, scene)) {
            StillKind.PET -> evenStages(PET_MARKERS.size)
            StillKind.CAR -> evenStages(CAR_STAGES)
            StillKind.FRAMES -> scene?.stages?.map { it.from } ?: emptyList()
        }
    }

    // Lets go of what is known about a scene whose frames or "Frames shown" changed
    fun forget(ref: SceneRef) {
        val encoded = ref.encode()
        synchronized(known) {
            stills.keys.removeAll { it.startsWith("$encoded|") }
            lastShown.keys.removeAll { it.startsWith("$encoded|") }
            sceneFiles.remove(encoded)
            generation++
        }
    }

    // Callers hold known
    private fun clearKnown() {
        stills.clear()
        lastShown.clear()
        sceneFiles.clear()
        generation++
    }

    init {
        // A scene replaced under the same local id (a remake, a fix) bumps the edition; what was known of any scene
        // is then out of date
        viewModelScope.launch {
            settings.picked.map { it.edition }.distinctUntilChanged().collect { next ->
                val changed = synchronized(known) {
                    if (next == edition) false else {
                        edition = next
                        clearKnown()
                        true
                    }
                }
                if (changed) _facts.value.keys.forEach(::refreshFacts)
            }
        }
    }

    private companion object {
        // Enough for the built-in scenes and a few of the user's, so swiping back and forth decodes nothing again
        const val STILLS_KEPT = 12
        const val PHOTO_PX = 96
    }
}
