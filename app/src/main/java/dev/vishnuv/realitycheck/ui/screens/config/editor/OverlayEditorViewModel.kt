package dev.vishnuv.realitycheck.ui.screens.config.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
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

    init {
        // Initial state pushed to history
        history.add(_state.value)
    }

    private fun pushHistory(newState: OverlayState) {
        history.add(newState)
        redoStack.clear()
        _state.value = newState
    }

    fun undo() {
        if (history.size > 1) {
            val currentState = history.removeAt(history.lastIndex)
            redoStack.add(currentState)
            _state.value = history.last()
        }
    }

    fun redo() {
        if (redoStack.isNotEmpty()) {
            val nextState = redoStack.removeAt(redoStack.lastIndex)
            history.add(nextState)
            _state.value = nextState
        }
    }

    val canUndo: Boolean get() = history.size > 1
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun updateBackgroundColor(color: Color) {
        pushHistory(_state.value.copy(backgroundColor = color))
    }

    fun updateBackgroundImage(uri: String?) {
        pushHistory(_state.value.copy(backgroundImageUri = uri))
    }

    fun addTextOverlay() {
        val newText = TextOverlay(
            text = "Tap to edit",
            color = Color.White,
            offset = Offset(0f, 0f)
        )
        pushHistory(
            _state.value.copy(
                textOverlays = _state.value.textOverlays + newText,
                selectedTextId = newText.id
            )
        )
    }

    fun removeTextOverlay(id: String) {
        pushHistory(
            _state.value.copy(
                textOverlays = _state.value.textOverlays.filter { it.id != id },
                selectedTextId = if (_state.value.selectedTextId == id) null else _state.value.selectedTextId
            )
        )
    }

    fun updateTextOverlay(id: String, text: String) {
        val overlays = _state.value.textOverlays.map {
            if (it.id == id) it.copy(text = text) else it
        }
        pushHistory(_state.value.copy(textOverlays = overlays))
    }

    fun updateTextColor(color: Color) {
        val id = _state.value.selectedTextId ?: return
        val overlays = _state.value.textOverlays.map {
            if (it.id == id) it.copy(color = color) else it
        }
        pushHistory(_state.value.copy(textOverlays = overlays))
    }
    
    fun updateTextFont(fontFamily: FontFamily) {
        val id = _state.value.selectedTextId ?: return
        val overlays = _state.value.textOverlays.map {
            if (it.id == id) it.copy(fontFamily = fontFamily) else it
        }
        pushHistory(_state.value.copy(textOverlays = overlays))
    }

    fun updateFontSize(delta: Float) {
        val id = _state.value.selectedTextId ?: return
        val overlays = _state.value.textOverlays.map {
            if (it.id == id) {
                it.copy(fontSizeSp = (it.fontSizeSp + delta).coerceIn(12f, 120f))
            } else it
        }
        pushHistory(_state.value.copy(textOverlays = overlays))
    }

    fun updateTextTransform(id: String, pan: Offset, zoom: Float, rotationDelta: Float) {
        val overlays = _state.value.textOverlays.map {
            if (it.id == id) {
                // Remove the incorrect compensation that was causing high-speed movement.
                // pan is already in the parent coordinate system relative to the layout position.
                it.copy(
                    offset = Offset(it.offset.x + pan.x, it.offset.y + pan.y),
                    scale = (it.scale * zoom).coerceIn(0.5f, 5f),
                    rotation = it.rotation + rotationDelta
                )
            } else it
        }
        // Update directly during gesture to avoid history spam
        _state.update { it.copy(textOverlays = overlays) }
    }
    
    fun finalizeTextTransform() {
        if (_state.value != history.lastOrNull()) {
            history.add(_state.value)
            redoStack.clear()
        }
    }

    fun selectTextOverlay(id: String?) {
        _state.update { it.copy(selectedTextId = id) }
    }
}
