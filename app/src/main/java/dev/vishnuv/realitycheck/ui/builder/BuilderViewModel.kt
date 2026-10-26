package dev.vishnuv.realitycheck.ui.builder

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.pack.PackCompiler
import dev.vishnuv.realitycheck.pack.PackDraft
import dev.vishnuv.realitycheck.pack.PackStore
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Listed in this order: what is required first, so an optional slot can't be mistaken for the final one
enum class Slot(val label: String, val required: Boolean, val missing: String) {
    START("Start (untouched)", true, "Start image"),
    END("Final (at the daily limit)", true, "Final image"),
    MIDDLE_1("In between 1 (optional)", false, ""),
    MIDDLE_2("In between 2 (optional)", false, ""),
    MIDDLE_3("In between 3 (optional)", false, ""),
    PROJECTILE("What gets thrown", true, "what gets thrown"),
    MARK("Mark left by a hit (optional)", false, ""),
    ;

    companion object {
        // Stage order in the pack: start, the in-between images, final
        val STAGES = listOf(START, MIDDLE_1, MIDDLE_2, MIDDLE_3, END)
    }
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
    val artDirection: ArtDirection = ArtDirection.UP,
    // left, top, right, bottom as fractions of the start image
    val region: List<Float> = listOf(0.2f, 0.3f, 0.8f, 0.85f),
    val saving: Boolean = false,
    val error: String? = null,
) {
    // What still keeps Save disabled, in words
    val missing: List<String> get() =
        listOfNotNull("a name".takeIf { name.isBlank() }) + Slot.entries.filter { it.required && it !in images }.map { it.missing }
    val canSave: Boolean get() = !saving && missing.isEmpty()
}

@HiltViewModel
class BuilderViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: PackStore,
) : ViewModel() {
    private val _state = MutableStateFlow(BuilderState())
    val state = _state.asStateFlow()

    fun setName(name: String) = _state.update { it.copy(name = name.take(40)) }
    fun setAlongPath(on: Boolean) = _state.update { it.copy(alongPath = on) }
    fun setArtDirection(direction: ArtDirection) = _state.update { it.copy(artDirection = direction) }
    fun setRegion(region: List<Float>) = _state.update { it.copy(region = region) }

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

    fun clear(slot: Slot) = _state.update { it.copy(images = it.images - slot, thumbs = it.thumbs - slot) }

    fun save(onSaved: (String) -> Unit) {
        val s = _state.value
        if (!s.canSave) return
        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            val draft = PackDraft(
                name = s.name,
                stages = Slot.STAGES.mapNotNull { s.images[it] },
                projectile = s.images.getValue(Slot.PROJECTILE),
                decal = s.images[Slot.MARK],
                hitRegion = s.region,
                projectileAlongPath = s.alongPath,
                projectileAngle = s.artDirection.angle,
            )
            val result = withContext(Dispatchers.IO) { runCatching { PackCompiler(context.contentResolver, store).compile(draft) } }
            result.onSuccess { onSaved(it.localId) }
                .onFailure { e -> _state.update { it.copy(saving = false, error = e.message ?: "Couldn't save the scene") } }
        }
    }

    private companion object {
        const val THUMB_PX = 240
        const val EDITOR_PX = 720
    }
}

private fun decodeThumb(resolver: ContentResolver, uri: Uri, maxPx: Int): Bitmap {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            val scale = minOf(1f, maxPx.toFloat() / maxOf(info.size.width, info.size.height))
            decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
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
