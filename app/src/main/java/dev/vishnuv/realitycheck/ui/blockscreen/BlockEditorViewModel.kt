package dev.vishnuv.realitycheck.ui.blockscreen

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.blockscreen.Align
import dev.vishnuv.realitycheck.blockscreen.Background
import dev.vishnuv.realitycheck.blockscreen.BlockDesign
import dev.vishnuv.realitycheck.blockscreen.BlockScreens
import dev.vishnuv.realitycheck.blockscreen.DesignFont
import dev.vishnuv.realitycheck.blockscreen.MAX_CHARS
import dev.vishnuv.realitycheck.blockscreen.MAX_LAYERS
import dev.vishnuv.realitycheck.blockscreen.MAX_SCALE
import dev.vishnuv.realitycheck.blockscreen.MIN_SCALE
import dev.vishnuv.realitycheck.blockscreen.Owner
import dev.vishnuv.realitycheck.blockscreen.PALETTE
import dev.vishnuv.realitycheck.blockscreen.PHOTO_FILE
import dev.vishnuv.realitycheck.blockscreen.Pill
import dev.vishnuv.realitycheck.blockscreen.TextLayer
import dev.vishnuv.realitycheck.blockscreen.UndoStack
import dev.vishnuv.realitycheck.blockscreen.decodeBounded
import dev.vishnuv.realitycheck.blockscreen.newDesign
import dev.vishnuv.realitycheck.blockscreen.parseDesign
import dev.vishnuv.realitycheck.blockscreen.toJson
import dev.vishnuv.realitycheck.data.AppLimit
import dev.vishnuv.realitycheck.data.AppLimitDao
import java.io.File
import java.util.UUID
import javax.inject.Inject
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import dev.vishnuv.realitycheck.stats.Stats

/**
 * What the editor shows. [design] is null until the first load. [editing] is the layer in the text tool: a
 * copy of one on the canvas, or a new one that joins the canvas only when Done has text.
 */
data class EditorState(
    val design: BlockDesign? = null,
    val photo: ImageBitmap? = null,
    val selectedId: String? = null,
    val editingId: String? = null,
    val canUndo: Boolean = false,
    val shared: Boolean = false,
    val saving: Boolean = false,
    val app: String = "",
    val editing: TextLayer? = null,
    val failure: EditorFailure? = null,
    // The saved design couldn't be read: the editor says so and offers a new one or Close; nothing overwrites it unless saved
    val loadFailed: Boolean = false,
)

enum class EditorFailure { SAVE, PHOTO }

/** What the editor needs from Android, so the model runs on the JVM in tests. Every call is disk I/O. */
interface EditorIo {
    /** Where this app's draft photos live (cacheDir/block_draft/<pkg>). */
    fun draftDir(packageName: String): File
    fun importPhoto(uri: Uri, out: File)
    fun decode(file: File): ImageBitmap?
    fun appLabel(packageName: String): String
    fun log(what: String, e: Throwable)
}

private class AndroidEditorIo(private val context: Context) : EditorIo {
    override fun draftDir(packageName: String) = File(context.cacheDir, "block_draft/$packageName")

    override fun importPhoto(uri: Uri, out: File) {
        val input = context.contentResolver.openInputStream(uri) ?: throw IllegalArgumentException("No picture")
        dev.vishnuv.realitycheck.blockscreen.importPhoto(input, out)
    }

    override fun decode(file: File): ImageBitmap? = decodeBounded(file)?.asImageBitmap()

    override fun appLabel(packageName: String): String = try {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        packageName
    }

    override fun log(what: String, e: Throwable) {
        Stats.error("block editor: $what", e)
    }
}

// One undo step: the design and the draft photo file it shows
private data class Draft(val design: BlockDesign, val photo: File?)

/**
 * The block screen editor for one limited app. The draft (the design's JSON, its photo file, the switch) is
 * kept in [savedState] after every finished change, so a trip to the photo picker that kills the process
 * comes back to it. Undo lives in memory only. The model belongs to the activity, so [open] starts a draft
 * and [finish] forgets it; a second [open] for the same app (a rotation) keeps the one in hand.
 *
 * Picked photos are copied into the draft directory, one file per pick, so undo can go back to an earlier
 * one; the directory goes when the draft does.
 */
@HiltViewModel
class BlockEditorViewModel internal constructor(
    private val savedState: SavedStateHandle,
    private val store: BlockScreens,
    private val limits: AppLimitDao,
    private val io: EditorIo,
    private val ioDispatcher: CoroutineDispatcher,
    private val random: Random,
) : ViewModel() {

    @Inject
    constructor(
        savedState: SavedStateHandle,
        store: BlockScreens,
        limits: AppLimitDao,
        @ApplicationContext context: Context,
    ) : this(savedState, store, limits, AndroidEditorIo(context), Dispatchers.IO, Random.Default)

    private val _state = MutableStateFlow(EditorState())
    val state: StateFlow<EditorState> = _state.asStateFlow()

    private var packageName: String? = null
    private var limitToSave: Int? = null
    private var photoFile: File? = null
    private var undo = UndoStack<Draft>()
    // The draft before the gesture under way, pushed once when it ends
    private var gestureStart: Draft? = null
    private var photoJob: Job? = null
    private var loadJob: Job? = null
    // Deleting a finished draft's files; the next load waits for it, so it can't delete the new draft's photo
    private var cleanup: Job? = null
    // The shape a new design takes after a failed load
    private var failedAspect = 0f

    init {
        // After a process death the draft is in saved state before the screen asks for it, so a photo
        // picked just before the death still has a design to land on
        savedState.get<String>(KEY_PKG)?.let { pkg -> restore(pkg) }
    }

    /** Whether leaving would lose something: the design, its photo or the switch differ from the start. */
    val dirty: Boolean
        get() {
            val design = _state.value.design ?: return false
            return design.toJson() != savedState.get<String>(KEY_START) ||
                photoFile?.path != savedState.get<String>(KEY_START_PHOTO) ||
                _state.value.shared != (savedState.get<Boolean>(KEY_START_SHARED) ?: false)
        }

    /**
     * Opens [pkg]'s draft. A fresh one starts from the design the block screen would show (the app's own, or
     * a copy of the shared one), or a new one of [aspect] on a random colour. With [shared] (editing the shared
     * design) the shared design comes first and the switch starts on. False for a name that isn't a package's.
     */
    fun open(pkg: String, limitToSave: Int?, shared: Boolean, aspect: Float): Boolean {
        // The name becomes a directory name, so anything else is refused
        if (!PACKAGE_NAME.matches(pkg)) return false
        this.limitToSave = limitToSave
        if (packageName == pkg) return true
        if (savedState.get<String>(KEY_PKG) == pkg && restore(pkg)) return true
        clearSaved()
        packageName = pkg
        photoFile = null
        undo = UndoStack()
        gestureStart = null
        savedState[KEY_PKG] = pkg
        _state.value = EditorState(shared = shared)
        val before = cleanup
        loadJob = viewModelScope.launch {
            before?.join()
            val (draft, label, bitmap) = withContext(ioDispatcher) {
                // A design that can't be read or copied (a full disk) is reported, never swapped for a new one:
                // a check on a blank stand-in would overwrite the design the user never saw
                val draft = try {
                    val dir = io.draftDir(pkg).apply { deleteRecursively(); mkdirs() }
                    val own = { store.load(Owner.App(pkg)) }
                    val common = { store.load(Owner.Shared) }
                    val loaded = if (shared) common() ?: own() else own() ?: common()
                    if (loaded == null) {
                        Draft(newDesign(aspect, random), null)
                    } else {
                        val copy = loaded.photo?.let { photo -> File(dir, PHOTO_FILE).also { out -> photo.copyTo(out, overwrite = true) } }
                        Draft(withUniqueIds(loaded.design), copy)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    io.log("design load failed", e)
                    null
                }
                Triple(draft, io.appLabel(pkg), draft?.photo?.let(::decodeSafely))
            }
            if (draft == null) {
                failedAspect = aspect
                _state.update { it.copy(loadFailed = true, app = label) }
                return@launch
            }
            photoFile = draft.photo
            savedState[KEY_START] = draft.design.toJson()
            savedState[KEY_START_PHOTO] = draft.photo?.path
            savedState[KEY_START_SHARED] = shared
            savedState[KEY_SHARED] = shared
            _state.update { it.copy(design = draft.design, photo = bitmap, app = label) }
            persist()
        }
        return true
    }

    /**
     * New design, after a design that couldn't be opened. Only a draft: the old files stay until the user
     * saves, so leaving from here loses nothing.
     */
    fun startFresh() {
        if (!_state.value.loadFailed || packageName == null) return
        val design = newDesign(failedAspect, random)
        photoFile = null
        savedState[KEY_START] = design.toJson()
        savedState[KEY_START_PHOTO] = null
        savedState[KEY_START_SHARED] = _state.value.shared
        _state.update { it.copy(design = design, loadFailed = false) }
        persist()
    }

    /** Leaves the draft: the next [open] starts again from what is saved. */
    fun finish() {
        loadJob?.cancel()
        photoJob?.cancel()
        val before = cleanup
        packageName?.let { pkg ->
            cleanup = viewModelScope.launch(ioDispatcher) {
                before?.join()
                io.draftDir(pkg).deleteRecursively()
            }
        }
        clearSaved()
        packageName = null
        photoFile = null
        undo = UndoStack()
        gestureStart = null
        _state.value = EditorState()
    }

    fun select(id: String?) {
        if (_state.value.editing != null) return
        _state.update { it.copy(selectedId = id?.takeIf { want -> it.design?.layers?.any { l -> l.id == want } == true }) }
    }

    /** Opens the text tool on a new text at ([cx], [cy]), in the look of the last text. */
    fun addText(cx: Float, cy: Float) {
        val s = _state.value
        val design = s.design ?: return
        if (s.editing != null || s.saving || design.layers.size >= MAX_LAYERS) return
        val last = design.layers.lastOrNull()
        val layer = TextLayer(
            id = newId(design.layers.map { it.id }.toSet()),
            text = "",
            argb = last?.argb ?: WHITE,
            font = last?.font ?: DesignFont.BOLD,
            pill = last?.pill ?: Pill.NONE,
            align = Align.CENTER,
            cx = cx.coerceIn(0f, 1f),
            cy = cy.coerceIn(0f, 1f),
            scale = 1f,
            rotation = 0f,
        )
        _state.update { it.copy(editing = layer, editingId = layer.id, selectedId = null) }
    }

    /** Opens the text tool on the layer [id]. */
    fun edit(id: String) {
        val s = _state.value
        if (s.editing != null || s.saving) return
        val layer = s.design?.layers?.find { it.id == id } ?: return
        _state.update { it.copy(editing = layer, editingId = id, selectedId = null) }
    }

    /** Done in the text tool. An empty text deletes the layer (or adds nothing, for a new one). */
    fun commitText(id: String, text: String, font: DesignFont, argb: Int, pill: Pill, align: Align) {
        val s = _state.value
        val design = s.design ?: return
        val editing = s.editing?.takeIf { it.id == id } ?: return
        val words = text.take(MAX_CHARS).trimEnd()
        val onCanvas = design.layers.any { it.id == id }
        val next = when {
            words.isBlank() -> if (onCanvas) design.copy(layers = design.layers.filterNot { it.id == id }) else design
            onCanvas -> design.copy(
                layers = design.layers.map { if (it.id == id) it.copy(text = words, font = font, argb = argb, pill = pill, align = align) else it },
            )
            else -> design.copy(layers = design.layers + editing.copy(text = words, font = font, argb = argb, pill = pill, align = align))
        }
        _state.update { it.copy(editing = null, editingId = null) }
        change(next, photoFile)
    }

    /** A live move of layer [id]; the gesture's one undo step is pushed by [endGesture]. */
    fun transform(id: String, cx: Float, cy: Float, scale: Float, rotation: Float) {
        val design = _state.value.design ?: return
        if (design.layers.none { it.id == id }) return
        if (gestureStart == null) gestureStart = Draft(design, photoFile)
        val next = design.copy(
            layers = design.layers.map {
                if (it.id == id) it.copy(cx = cx.coerceIn(0f, 1f), cy = cy.coerceIn(0f, 1f), scale = scale.coerceIn(MIN_SCALE, MAX_SCALE), rotation = rotation) else it
            },
        )
        _state.update { it.copy(design = next) }
    }

    fun endGesture() {
        val start = gestureStart ?: return
        gestureStart = null
        if (start.design == _state.value.design) return
        undo.push(start)
        _state.update { it.copy(canUndo = true) }
        persist()
    }

    /** Deletes layer [id]. Dropped in the bin mid-gesture, undo brings it back where the drag began. */
    fun delete(id: String) {
        val design = _state.value.design ?: return
        val before = gestureStart ?: Draft(design, photoFile)
        gestureStart = null
        if (design.layers.none { it.id == id }) return
        undo.push(before)
        val next = design.copy(layers = design.layers.filterNot { it.id == id })
        _state.update { it.copy(design = next, canUndo = true, selectedId = it.selectedId.takeIf { sel -> sel != id }) }
        persist()
    }

    /** A colour background; it replaces the photo, and the text stays. */
    fun setColour(argb: Int) {
        val design = _state.value.design ?: return
        photoJob?.cancel()
        _state.update { it.copy(photo = null) }
        change(design.copy(background = Background.Colour(argb)), null)
    }

    /** Copies the picked picture into the draft and makes it the background. */
    fun setPhoto(uri: Uri) = takePhoto { out -> io.importPhoto(uri, out) }

    // [write] puts the picture in the draft file it is given (a Uri can't be made in a JVM test)
    internal fun takePhoto(write: (File) -> Unit) {
        val pkg = packageName ?: return
        if (_state.value.design == null) return
        val n = (savedState.get<Int>(KEY_PHOTO_N) ?: 0) + 1
        savedState[KEY_PHOTO_N] = n
        photoJob?.cancel()
        photoJob = viewModelScope.launch {
            val picked = try {
                withContext(ioDispatcher) {
                    val out = File(io.draftDir(pkg).apply { mkdirs() }, "photo-$n.jpg")
                    write(out)
                    out to decodeSafely(out)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                io.log("photo import failed", e)
                null
            } catch (e: OutOfMemoryError) {
                // An Error, so uncaught it would kill the process, and ReelService with it
                io.log("photo import failed", e)
                null
            }
            val design = _state.value.design
            if (picked == null || design == null) {
                _state.update { it.copy(failure = EditorFailure.PHOTO) }
                return@launch
            }
            _state.update { it.copy(photo = picked.second) }
            change(design.copy(background = Background.Photo()), picked.first)
        }
    }

    fun undo() {
        if (_state.value.editing != null || _state.value.saving) return
        val draft = undo.pop() ?: return
        gestureStart = null
        val photoChanged = draft.photo?.path != photoFile?.path
        photoFile = draft.photo
        _state.update { it.copy(design = draft.design, selectedId = null, canUndo = undo.canUndo, photo = if (draft.photo == null) null else it.photo) }
        persist()
        if (photoChanged && draft.photo != null) showPhoto(draft.photo)
    }

    fun setShared(on: Boolean) {
        _state.update { it.copy(shared = on) }
        savedState[KEY_SHARED] = on
    }

    fun failureShown() {
        _state.update { it.copy(failure = null) }
    }

    /**
     * Saves the limit (when the sheet had a new one) and then the design: as the shared design with the switch
     * on, which drops this app's own, or as this app's own. [onDone] runs once both are written, told whether a
     * limit was saved (so the caller can ask for the access it needs); a failure keeps the editor open and says so.
     */
    fun save(onDone: (savedLimit: Boolean) -> Unit) {
        val s = _state.value
        val design = s.design ?: return
        val pkg = packageName ?: return
        if (s.saving || s.editing != null || s.loadFailed) return
        val limit = limitToSave
        val photo = photoFile
        _state.update { it.copy(saving = true, selectedId = null) }
        viewModelScope.launch {
            val saved = try {
                withContext(ioDispatcher) {
                    if (limit != null) limits.set(AppLimit(pkg, limit))
                    if (s.shared) store.saveShared(pkg, design, photo) else store.save(Owner.App(pkg), design, photo)
                }
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                io.log("design save failed", e)
                false
            }
            if (saved) {
                onDone(limit != null)
                finish()
            } else {
                _state.update { it.copy(saving = false, failure = EditorFailure.SAVE) }
            }
        }
    }

    private fun change(next: BlockDesign, photo: File?) {
        val design = _state.value.design ?: return
        if (next == design && photo?.path == photoFile?.path) return
        undo.push(Draft(design, photoFile))
        photoFile = photo
        _state.update { it.copy(design = next, canUndo = true, selectedId = it.selectedId.takeIf { id -> next.layers.any { l -> l.id == id } }) }
        persist()
    }

    private fun persist() {
        val design = _state.value.design ?: return
        savedState[KEY_DESIGN] = design.toJson()
        savedState[KEY_PHOTO] = photoFile?.path
        savedState[KEY_SHARED] = _state.value.shared
    }

    // False when there is no draft to bring back (none saved yet, or one that no longer reads)
    private fun restore(pkg: String): Boolean {
        // The name becomes a directory name here too, so a saved one is held to the same rule as an opened one
        if (!PACKAGE_NAME.matches(pkg)) return false
        val saved = savedState.get<String>(KEY_DESIGN)?.let(::parseDesign) ?: return false
        packageName = pkg
        undo = UndoStack()
        gestureStart = null
        // The cache can be cleared while the app is gone; a lost photo turns into a colour, as in the store
        val photo = savedState.get<String>(KEY_PHOTO)?.let(::File)?.takeIf { it.isFile }
        val design = if (saved.background is Background.Photo && photo == null) saved.copy(background = Background.Colour(PALETTE[0])) else saved
        photoFile = photo
        _state.value = EditorState(design = withUniqueIds(design), shared = savedState.get<Boolean>(KEY_SHARED) ?: false)
        viewModelScope.launch {
            val label = withContext(ioDispatcher) { io.appLabel(pkg) }
            _state.update { it.copy(app = label) }
        }
        if (photo != null) showPhoto(photo)
        return true
    }

    private fun showPhoto(file: File) {
        photoJob?.cancel()
        photoJob = viewModelScope.launch {
            val bitmap = withContext(ioDispatcher) { decodeSafely(file) }
            if (photoFile?.path == file.path) _state.update { it.copy(photo = bitmap) }
        }
    }

    private fun decodeSafely(file: File): ImageBitmap? = try {
        io.decode(file)
    } catch (e: Exception) {
        io.log("photo decode failed", e)
        null
    } catch (e: OutOfMemoryError) {
        io.log("photo decode failed", e)
        null
    }

    private fun clearSaved() {
        KEYS.forEach { savedState.remove<Any>(it) }
    }

    // Layer ids must be unique for selection and gestures; a hand-edited file can repeat one
    private fun withUniqueIds(design: BlockDesign): BlockDesign {
        val seen = mutableSetOf<String>()
        val all = design.layers.map { it.id }.toMutableSet()
        return design.copy(
            layers = design.layers.map { layer ->
                if (seen.add(layer.id)) {
                    layer
                } else {
                    val id = newId(all)
                    all += id
                    seen += id
                    layer.copy(id = id)
                }
            },
        )
    }

    private fun newId(taken: Set<String>): String {
        while (true) {
            val id = "t" + UUID.randomUUID().toString().take(8)
            if (id !in taken) return id
        }
    }

    private companion object {
        const val KEY_PKG = "block_editor.pkg"
        const val KEY_DESIGN = "block_editor.design"
        const val KEY_PHOTO = "block_editor.photo"
        const val KEY_SHARED = "block_editor.shared"
        const val KEY_START = "block_editor.start"
        const val KEY_START_PHOTO = "block_editor.start_photo"
        const val KEY_START_SHARED = "block_editor.start_shared"
        const val KEY_PHOTO_N = "block_editor.photo_n"
        val KEYS = listOf(KEY_PKG, KEY_DESIGN, KEY_PHOTO, KEY_SHARED, KEY_START, KEY_START_PHOTO, KEY_START_SHARED, KEY_PHOTO_N)
        val PACKAGE_NAME = Regex("""[A-Za-z0-9_]+(\.[A-Za-z0-9_]+)+""")
        const val WHITE = 0xFFFFFFFF.toInt()
    }
}
