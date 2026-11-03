package dev.vishnuv.realitycheck.ui.scenes

import android.content.Context
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.cloud.OurAi
import dev.vishnuv.realitycheck.cloud.SceneJob
import dev.vishnuv.realitycheck.data.SettingsRepository
import dev.vishnuv.realitycheck.overlay.SceneArt
import dev.vishnuv.realitycheck.overlay.SceneStill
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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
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
) : ViewModel() {
    private val _facts = MutableStateFlow<Map<String, SceneFacts>>(emptyMap())
    val facts: StateFlow<Map<String, SceneFacts>> = _facts.asStateFlow()
    private val loading = Mutex()

    // Reads the job of each scene that has no facts yet; going back and forth costs no reads
    fun load(packs: List<InstalledPack>) {
        viewModelScope.launch {
            loading.withLock {
                val ids = packs.map { it.localId }
                val known = _facts.value.filterKeys { it in ids }
                val now = System.currentTimeMillis()
                val fresh = ids.filter { it !in known }.map { localId ->
                    async {
                        val jobId = ourAi.jobFor(localId)
                        val job = jobId?.let { ourAi.sceneJobNow(it) }
                        sceneFacts(localId, job, linked = jobId != null, remakeRunning = ourAi.remakeFor(localId) != null, nowMillis = now)
                    }
                }.awaitAll()
                _facts.value = known + fresh.associateBy { it.localId }
            }
        }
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
    // Guards the three maps below; never held while decoding
    private val known = Any()
    // The last few stills drawn, by "scene|index|size"
    private val stills = object : LinkedHashMap<String, ImageBitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>) = size > STILLS_KEPT
    }
    // A frame scene's file is read once, for its stage count; null is a scene that won't read
    private val sceneFiles = HashMap<String, SceneFile?>()
    // Scenes that drew the cat, since what they ask for is not what they got
    private val drewCat = HashSet<String>()

    // The scene's still at today's count, or null on any failure. The cache is keyed on the kind that was
    // drawn, not on the kind asked for: a broken pack draws the cat, whose stages are not the pack's.
    suspend fun still(ref: SceneRef, count: Int, limit: Int, sizePx: Int): ImageBitmap? = try {
        withContext(Dispatchers.Default) {
            cached(ref, count, limit, sizePx) ?: run {
                val shown = settings.framesShown(ref)
                decoding.withLock {
                    // Another card may have drawn it while this one waited
                    cached(ref, count, limit, sizePx) ?: draw(ref, count, limit, sizePx, shown)
                }
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private fun cached(ref: SceneRef, count: Int, limit: Int, sizePx: Int): ImageBitmap? {
        val encoded = ref.encode()
        val scene = sceneFile(ref, encoded)
        val key = keyOf(encoded, kindOf(ref, encoded, scene), scene, count, limit, sizePx)
        return synchronized(known) { stills[key] }
    }

    private fun draw(ref: SceneRef, count: Int, limit: Int, sizePx: Int, shown: Int?): ImageBitmap? {
        val encoded = ref.encode()
        val scene = sceneFile(ref, encoded)
        val kind = kindOf(ref, encoded, scene)
        val index = stillIndex(kind, scene.takeIf { kind == StillKind.FRAMES }, count, limit)
        val drawn = SceneStill.render(context, ref, store, sizePx, stages = setOf(index), framesShown = shown)
        val bitmap = drawn.at(count, limit)?.asImageBitmap() ?: return null
        synchronized(known) {
            if (drawn.kind != kind) drewCat += encoded
            stills[keyOf(encoded, drawn.kind, drawn.scene, count, limit, sizePx)] = bitmap
        }
        return bitmap
    }

    // What the scene should draw: its own kind, or the cat once it is known to fall back
    private fun kindOf(ref: SceneRef, encoded: String, scene: SceneFile?): StillKind {
        if (synchronized(known) { encoded in drewCat }) return StillKind.PET
        val kind = stillKindFor(ref, packExists = ref !is SceneRef.Installed || scene != null)
        return if (kind == StillKind.FRAMES && scene == null) StillKind.PET else kind
    }

    private fun keyOf(encoded: String, kind: StillKind, scene: SceneFile?, count: Int, limit: Int, sizePx: Int) =
        "$encoded|${stillIndex(kind, scene.takeIf { kind == StillKind.FRAMES }, count, limit)}|$sizePx"

    private fun sceneFile(ref: SceneRef, encoded: String): SceneFile? {
        if (ref is SceneRef.BuiltIn) return null
        synchronized(known) { if (sceneFiles.containsKey(encoded)) return sceneFiles[encoded] }
        val read = when (ref) {
            is SceneRef.Installed -> store.scene(ref.localId)
            is SceneRef.Lab -> runCatching {
                val text = context.assets.open("scenes/${ref.id}/scene.json").bufferedReader().use { it.readText() }
                (parseScene(text) as? ParsedScene.Ok)?.scene
            }.getOrNull()
            is SceneRef.BuiltIn -> null
        }
        synchronized(known) { sceneFiles[encoded] = read }
        return read
    }

    // The scene's saved "Frames shown" (null: all of them)
    suspend fun framesShown(ref: SceneRef): Int? = settings.framesShown(ref)

    fun setFramesShown(ref: SceneRef, frames: Int?) {
        viewModelScope.launch {
            forget(ref)
            settings.setFramesShown(ref, frames)
            // A card may have drawn with the old value while it was being saved
            forget(ref)
        }
    }

    // Lets go of what is known about a scene whose frames or "Frames shown" changed
    fun forget(ref: SceneRef) {
        val encoded = ref.encode()
        synchronized(known) {
            stills.keys.removeAll { it.startsWith("$encoded|") }
            sceneFiles.remove(encoded)
            drewCat.remove(encoded)
        }
    }

    private companion object {
        const val STILLS_KEPT = 6
        const val PHOTO_PX = 96
    }
}

// Which remake is running for a scene is the cloud layer's to say (Task 5, SceneLinks.pendingRemake). Until that
// is merged this has no answer; a member of that name takes over from here.
private fun OurAi.remakeFor(localId: String): String? = null
