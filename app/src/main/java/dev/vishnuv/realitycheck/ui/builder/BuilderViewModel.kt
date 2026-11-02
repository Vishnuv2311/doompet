package dev.vishnuv.realitycheck.ui.builder

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.core.content.FileProvider
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.pack.PackCompiler
import dev.vishnuv.realitycheck.pack.PackDraft
import dev.vishnuv.realitycheck.pack.PackStore
import com.google.firebase.functions.FirebaseFunctionsException
import dev.vishnuv.realitycheck.cloud.Account
import dev.vishnuv.realitycheck.cloud.Job
import dev.vishnuv.realitycheck.cloud.OurAi
import dev.vishnuv.realitycheck.cloud.ResultsWorker
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.overlay.SceneArt
import dev.vishnuv.realitycheck.overlay.Scenes
import dev.vishnuv.realitycheck.scene.LifePreset
import dev.vishnuv.realitycheck.scene.Region
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Listed in this order: what is required first, so an optional slot can't be mistaken for the final one.
// A stage's extra frame (parent set) is shown under its stage once that stage has an image.
enum class Slot(val label: String, val required: Boolean, val missing: String, val parent: Slot? = null) {
    START("Start (untouched)", true, "Start image"),
    START_ALT("Blink frame for Start (optional)", false, "", START),
    END("Final (at the daily limit)", true, "Final image"),
    MIDDLE_1("In between 1 (optional)", false, ""),
    MIDDLE_1_ALT("Blink frame for In between 1 (optional)", false, "", MIDDLE_1),
    MIDDLE_2("In between 2 (optional)", false, ""),
    MIDDLE_2_ALT("Blink frame for In between 2 (optional)", false, "", MIDDLE_2),
    MIDDLE_3("In between 3 (optional)", false, ""),
    MIDDLE_3_ALT("Blink frame for In between 3 (optional)", false, "", MIDDLE_3),
    PROJECTILE("What gets thrown", true, "what gets thrown"),
    MARK("Mark left by a hit (optional)", false, ""),
    ;

    companion object {
        // Stage order in the pack: start, the in-between images, final. The final stage never moves, so
        // it has no blink frame.
        val STAGES = listOf(START, MIDDLE_1, MIDDLE_2, MIDDLE_3, END)

        fun altOf(stage: Slot) = entries.firstOrNull { it.parent == stage }
    }
}

enum class LifeChoice(val label: String, val value: String) {
    CREATURE("Alive (breathes, hops)", "CREATURE"),
    OBJECT("Object (rocks, shudders)", "OBJECT"),
    STILL("Still", "STILL"),
}

// Which way the thrown thing's art points, so it can fly nose first
enum class ArtDirection(val label: String, val angle: Float) {
    UP("Up", -90f),
    RIGHT("Right", 0f),
    LEFT("Left", 180f),
    DOWN("Down", 90f),
}

data class BuilderState(
    val name: String = "",
    val images: Map<Slot, Uri> = emptyMap(),
    val thumbs: Map<Slot, ImageBitmap> = emptyMap(),
    val alongPath: Boolean = false,
    val life: LifeChoice = LifeChoice.OBJECT,
    val artDirection: ArtDirection = ArtDirection.UP,
    // left, top, right, bottom as fractions of the start image
    val region: List<Float> = listOf(0.2f, 0.3f, 0.8f, 0.85f),
    val saving: Boolean = false,
    val error: String? = null,
    // The prompt kit; life and flight come from the choices above
    val kit: KitInput = KitInput(),
    // The kit's slots, in the order the AI makes them, once the prompt was sent
    val kitSlots: List<Slot> = emptyList(),
    // Our AI makes the images instead of the user's own AI app
    val ourAi: Boolean = false,
    val signedIn: Boolean = false,
    val credits: Int? = null,
    // The latest Our AI job from this phone
    val job: Job? = null,
    // The photo is uploading and the job starting
    val starting: Boolean = false,
) {
    val kitInput: KitInput get() = kit.copy(life = life, alongPath = alongPath)

    // Where an incoming image most likely goes: the AI's next image after the last one placed (the user
    // may have skipped one), else the next empty slot. Blink frames are optional extras, never the guess.
    val suggestedSlot: Slot? get() {
        val after = kitSlots.drop(kitSlots.indexOfLast { it in images } + 1)
        return after.firstOrNull { it !in images } ?: kitSlots.firstOrNull { it !in images }
            ?: Slot.entries.firstOrNull { it !in images && it.parent == null }
    }

    // Slots an incoming image can be put in, in the order the AI makes them: a blink frame only once its
    // stage has an image, or when the kit asked for it
    val assignable: List<Slot> get() =
        (kitSlots + Slot.entries).distinct().filter { it.parent == null || it.parent in images || it in kitSlots }

    // What still keeps Save disabled, in words
    val missing: List<String> get() =
        listOfNotNull("a name".takeIf { name.isBlank() }) + Slot.entries.filter { it.required && it !in images }.map { it.missing }
    val canSave: Boolean get() = !saving && missing.isEmpty()

    // Start, Final and what gets thrown are enough to watch it play
    val canPreview: Boolean get() = Slot.START in images && Slot.END in images && Slot.PROJECTILE in images
}

@HiltViewModel
class BuilderViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: PackStore,
    private val inbox: ImageInbox,
    private val account: Account,
    private val ourAi: OurAi,
) : ViewModel() {
    private val _state = MutableStateFlow(BuilderState())
    val state = _state.asStateFlow()
    private var watching: kotlinx.coroutines.Job? = null
    val signInReady: Boolean get() = account.signInReady

    // Incoming images not yet put in a slot, with their thumbnails once decoded
    private val _tray = MutableStateFlow<List<Pair<File, ImageBitmap?>>>(emptyList())
    val tray = _tray.asStateFlow()

    init {
        viewModelScope.launch { account.user.collect { user -> _state.update { it.copy(signedIn = user != null) } } }
        viewModelScope.launch { account.credits.collect { credits -> _state.update { it.copy(credits = credits) } } }
        ourAi.lastJobId?.let { watch(it, quiet = true) }
        // Finished jobs whose push was missed
        viewModelScope.launch {
            runCatching { ourAi.unfetchedDone() }.getOrDefault(emptyList()).forEach { ResultsWorker.enqueue(context, it) }
        }
        viewModelScope.launch {
            inbox.images.collect { files ->
                val known = _tray.value.toMap()
                _tray.value = files.map { it to known[it] }
                files.filter { known[it] == null }.forEach { file ->
                    val thumb = withContext(Dispatchers.IO) {
                        runCatching { decodeThumb(context.contentResolver, Uri.fromFile(file), THUMB_PX).asImageBitmap() }.getOrNull()
                    }
                    if (thumb == null) inbox.discard(file)
                    else _tray.update { tray -> tray.map { if (it.first == file) file to thumb else it } }
                }
            }
        }
    }

    fun setName(name: String) = _state.update { it.copy(name = name.take(40)) }
    fun setAlongPath(on: Boolean) = _state.update { it.copy(alongPath = on) }
    fun setLife(life: LifeChoice) = _state.update { it.copy(life = life) }
    fun setArtDirection(direction: ArtDirection) = _state.update { it.copy(artDirection = direction) }
    fun setRegion(region: List<Float>) = _state.update { it.copy(region = region) }
    fun setKit(kit: KitInput) = _state.update { it.copy(kit = kit) }
    fun useOurAi(on: Boolean) = _state.update { it.copy(ourAi = on) }

    // activityContext: the sign-in sheet shows over the activity
    fun signIn(activityContext: Context) = viewModelScope.launch {
        runCatching { account.signIn(activityContext) }
            .onFailure { e -> _state.update { it.copy(error = "Couldn't sign in. ${e.message.orEmpty()}".trim()) } }
    }

    // Uploads the photo and starts an Our AI job (one credit). Its images arrive on the tray when done.
    fun startOurAi(photo: Uri) {
        if (_state.value.starting) return
        prepareKit()
        _state.update { it.copy(starting = true, error = null) }
        viewModelScope.launch {
            runCatching { ourAi.start(_state.value.kitInput, photo) }
                .onSuccess { watch(it) }
                .onFailure { e -> _state.update { it.copy(error = ourAiError(e)) } }
            _state.update { it.copy(starting = false) }
        }
    }

    // quiet: a job that already ended when the screen opened isn't news, so it shows only if it's still running
    private fun watch(jobId: String, quiet: Boolean = false) {
        watching?.cancel()
        watching = viewModelScope.launch {
            var shown = !quiet
            ourAi.job(jobId).collect { job ->
                if (job?.status == "done") ResultsWorker.enqueue(context, job.id)
                shown = shown || job?.running == true
                if (shown) _state.update { it.copy(job = job) }
            }
        }
    }

    private fun ourAiError(e: Throwable): String = when ((e as? FirebaseFunctionsException)?.code) {
        FirebaseFunctionsException.Code.RESOURCE_EXHAUSTED -> "No credits left. Buy a pack on the home screen."
        FirebaseFunctionsException.Code.PERMISSION_DENIED -> "Our AI is paused for this account."
        FirebaseFunctionsException.Code.UNAUTHENTICATED -> "Sign in first."
        else -> "Couldn't start Our AI. Check your connection and try again."
    }

    // Images from the gallery or the clipboard join the ones shared in
    fun addImages(uris: List<Uri>) {
        viewModelScope.launch {
            val added = withContext(Dispatchers.IO) { inbox.add(uris) }
            if (added < uris.size) _state.update { it.copy(error = "Some of those couldn't be used as images") }
        }
    }

    fun assign(file: File, slot: Slot) = pick(slot, Uri.fromFile(inbox.take(file)))

    // The slot Our AI made an image for, if it did
    fun hint(file: File): Slot? = inbox.hint(file)

    fun discard(file: File) = inbox.discard(file)

    // The user's photo, downscaled (and stripped of its metadata) into the folder FileProvider hands out,
    // ready to send to the AI with the prompt. Also fills in what the kit implies.
    suspend fun kitPhoto(photo: Uri): Uri {
        prepareKit()
        return withContext(Dispatchers.IO) {
            val bitmap = decodeThumb(context.contentResolver, photo, KIT_PHOTO_PX, software = true)
            // A cut-out keeps its transparency; a camera photo stays small as JPEG
            val dir = File(context.cacheDir, KIT_DIR).apply { deleteRecursively(); mkdirs() }
            val png = bitmap.hasAlpha()
            val file = File(dir, if (png) "photo.png" else "photo.jpg")
            file.outputStream().use {
                bitmap.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 90, it)
            }
            bitmap.recycle()
            FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        }
    }

    fun pick(slot: Slot, uri: Uri) {
        _state.update { it.copy(images = it.images + (slot to uri), error = null) }
        viewModelScope.launch {
            // The start image also backs the hit-area editor, so it is decoded larger
            val px = if (slot == Slot.START) EDITOR_PX else THUMB_PX
            val thumb = withContext(Dispatchers.IO) { runCatching { decodeThumb(context.contentResolver, uri, px) }.getOrNull() }
            if (thumb == null) {
                _state.update { it.copy(images = it.images - slot, error = "Couldn't read that image") }
            } else {
                _state.update { it.copy(thumbs = it.thumbs + (slot to thumb.asImageBitmap())) }
            }
        }
    }

    // Clearing a stage also clears its blink frame
    fun clear(slot: Slot) = _state.update {
        val gone = listOfNotNull(slot, Slot.altOf(slot))
        it.copy(images = it.images - gone.toSet(), thumbs = it.thumbs - gone.toSet())
    }

    fun save(onSaved: (String) -> Unit) {
        val s = _state.value
        if (!s.canSave) return
        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            val stageSlots = Slot.STAGES.filter { it in s.images }
            val draft = PackDraft(
                name = s.name,
                stages = stageSlots.map { s.images.getValue(it) },
                alts = stageSlots.withIndex()
                    .mapNotNull { (i, slot) -> Slot.altOf(slot)?.let(s.images::get)?.let { i to it } }
                    .toMap(),
                life = s.life.value,
                projectile = s.images.getValue(Slot.PROJECTILE),
                decal = s.images[Slot.MARK],
                hitRegion = s.region,
                projectileAlongPath = s.alongPath,
                projectileAngle = s.artDirection.angle,
            )
            val result = withContext(Dispatchers.IO) { runCatching { PackCompiler(context.contentResolver, store).compile(draft) } }
            result.onSuccess {
                reset()
                onSaved(it.localId)
            }
                .onFailure { e -> _state.update { it.copy(saving = false, error = e.message ?: "Couldn't save the scene") } }
        }
    }

    // The scene as it would play, decoded at the overlay's size from the picked images (not yet compiled)
    suspend fun preview(sizePx: Int): PreparedScene? {
        val s = _state.value
        if (!s.canPreview) return null
        return withContext(Dispatchers.Default) {
            runCatching {
                // Software bitmaps: the overlay views draw them and the dust puff scales them
                fun image(uri: Uri, px: Int) = decodeThumb(context.contentResolver, uri, px, software = true)
                val stageSlots = Slot.STAGES.filter { it in s.images }
                val art = SceneArt(
                    stages = stageSlots.map { image(s.images.getValue(it), sizePx) },
                    decal = s.images[Slot.MARK]?.let { image(it, sizePx / 4) },
                    hitRegion = Region(s.region[0], s.region[1], s.region[2], s.region[3]),
                    life = LifePreset.valueOf(s.life.value),
                    alts = stageSlots.map { slot -> Slot.altOf(slot)?.let(s.images::get)?.let { image(it, sizePx) } },
                )
                val projectile = image(s.images.getValue(Slot.PROJECTILE), Scenes.projectileSize(s.alongPath, sizePx))
                Scenes.still(context, art, projectile, s.alongPath, s.artDirection.angle, sizePx)
            }.getOrNull()
        }
    }

    // What sending the kit implies: the slots to expect, a name, and nose-first art pointing up
    private fun prepareKit() = _state.update {
        it.copy(
            kitSlots = PromptKit.slots(it.kitInput),
            name = it.name.ifBlank { it.kit.subject.trim().removePrefix("my ").replaceFirstChar(Char::uppercase).take(40) },
            artDirection = if (it.alongPath) ArtDirection.UP else it.artDirection,
        )
    }

    // A saved scene starts the next one from scratch
    private fun reset() {
        _state.update { BuilderState(ourAi = it.ourAi, signedIn = it.signedIn, credits = it.credits, job = it.job?.takeIf { j -> j.running }) }
        inbox.clear()
        File(context.cacheDir, KIT_DIR).deleteRecursively()
    }

    private companion object {
        const val THUMB_PX = 240
        const val EDITOR_PX = 720
        const val KIT_PHOTO_PX = 1536
        const val KIT_DIR = "kit"
    }
}

internal fun decodeThumb(resolver: ContentResolver, uri: Uri, maxPx: Int, software: Boolean = false): Bitmap {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            val scale = minOf(1f, maxPx.toFloat() / maxOf(info.size.width, info.size.height))
            decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
            // Hardware bitmaps can be drawn but not re-encoded
            if (software) decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxPx) sample *= 2
    return resolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: error("Unreadable image")
}
