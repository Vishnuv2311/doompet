package dev.vishnuv.realitycheck.ui.screens.config.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.cos
import kotlin.math.sin

class OverlayEditorViewModel : ViewModel() {

    private val _state = MutableStateFlow(OverlayState())
    val state: StateFlow<OverlayState> = _state.asStateFlow()

    private val history = mutableListOf<OverlayState>()
    private val redoStack = mutableListOf<OverlayState>()

    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    // Text currently open in the keyboard editor; null when the canvas is shown
    var editingText by mutableStateOf<TextOverlay?>(null)
        private set

    private var started = false

    init {
        history.add(_state.value)
    }

    /**
     * Sets up the canvas once per ViewModel. Without an image it behaves like a
     * WhatsApp text status: random color background with the keyboard already open.
     */
    fun start(imageUri: String?) {
        if (started) return
        started = true
        val initial = OverlayState(
            backgroundColor = statusBackgroundColors.random(),
            backgroundImageUri = imageUri
        )
        _state.value = initial
        history.clear()
        history.add(initial)
        redoStack.clear()
        refreshHistoryFlags()
        if (imageUri == null) startNewText()
    }

    private fun refreshHistoryFlags() {
        canUndo = history.size > 1
        canRedo = redoStack.isNotEmpty()
    }

    private fun pushHistory(newState: OverlayState) {
        history.add(newState)
        redoStack.clear()
        _state.value = newState
        refreshHistoryFlags()
    }

    fun undo() {
        if (history.size > 1) {
            val currentState = history.removeAt(history.lastIndex)
            redoStack.add(currentState)
            _state.value = history.last()
            refreshHistoryFlags()
        }
    }

    fun redo() {
        if (redoStack.isNotEmpty()) {
            val nextState = redoStack.removeAt(redoStack.lastIndex)
            history.add(nextState)
            _state.value = nextState
            refreshHistoryFlags()
        }
    }

    val hasChanges: Boolean get() = canUndo

    fun updateBackgroundColor(color: Color) {
        pushHistory(_state.value.copy(backgroundColor = color, backgroundImageUri = null))
    }

    fun updateBackgroundImage(uri: String?) {
        pushHistory(_state.value.copy(backgroundImageUri = uri))
    }

    fun startNewText() {
        // Reuse the style of the last text so consecutive texts look consistent
        val last = _state.value.textOverlays.lastOrNull()
        editingText = TextOverlay(
            color = last?.color ?: TextOverlay().color,
            font = last?.font ?: TextOverlay().font,
            background = last?.background ?: TextOverlay().background
        )
    }

    fun editText(id: String) {
        editingText = _state.value.textOverlays.find { it.id == id }
    }

    fun updateEditingText(transform: TextOverlay.() -> TextOverlay) {
        editingText = editingText?.transform()
    }

    fun commitEditingText() {
        val edited = editingText ?: return
        editingText = null
        val overlays = _state.value.textOverlays
        val exists = overlays.any { it.id == edited.id }
        when {
            edited.text.isBlank() && exists ->
                pushHistory(_state.value.copy(textOverlays = overlays.filter { it.id != edited.id }))
            edited.text.isBlank() -> Unit
            exists -> {
                val original = overlays.first { it.id == edited.id }
                if (original != edited) {
                    pushHistory(_state.value.copy(textOverlays = overlays.map { if (it.id == edited.id) edited else it }))
                }
            }
            else -> pushHistory(_state.value.copy(textOverlays = overlays + edited))
        }
    }

    /**
     * [localPan] arrives in the text's own (scaled and rotated) coordinate space,
     * so it is mapped back into canvas space before moving the text.
     */
    fun updateTextTransform(id: String, localPan: Offset, zoom: Float, rotationDelta: Float) {
        _state.update { current ->
            current.copy(textOverlays = current.textOverlays.map {
                if (it.id == id) {
                    val radians = Math.toRadians(it.rotation.toDouble())
                    val scaledX = localPan.x * it.scale
                    val scaledY = localPan.y * it.scale
                    val pan = Offset(
                        (scaledX * cos(radians) - scaledY * sin(radians)).toFloat(),
                        (scaledX * sin(radians) + scaledY * cos(radians)).toFloat()
                    )
                    it.copy(
                        offset = it.offset + pan,
                        scale = (it.scale * zoom).coerceIn(0.3f, 6f),
                        rotation = it.rotation + rotationDelta
                    )
                } else it
            })
        }
    }

    fun finalizeTextTransform() {
        if (_state.value != history.lastOrNull()) {
            history.add(_state.value)
            redoStack.clear()
            refreshHistoryFlags()
        }
    }

    // Deleting from the last committed state means undo puts the text back where the drag started
    fun deleteTextOverlay(id: String) {
        val committed = history.last()
        pushHistory(committed.copy(textOverlays = committed.textOverlays.filter { it.id != id }))
    }
}
