package dev.vishnuv.realitycheck.ui.builder

import android.content.ContentResolver
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.annotation.WorkerThread
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

// Images handed to DoomPet from other apps (shared from ChatGPT, pasted, picked in bulk) wait here until
// the user assigns each one to a slot. They are copied right away: a shared URI's read grant ends with
// the activity that received it. Everything here is untrusted until PackCompiler re-encodes it.
@Singleton
class ImageInbox @Inject constructor(@ApplicationContext private val context: Context) {
    private val dir = File(context.cacheDir, DIR)
    private val _images = MutableStateFlow<List<File>>(emptyList())
    val images = _images.asStateFlow()

    // Returns how many of the URIs were usable images
    @WorkerThread
    fun add(uris: List<Uri>): Int {
        dir.mkdirs()
        var added = 0
        for (uri in uris.take(MAX_IMAGES)) {
            if (_images.value.size >= MAX_IMAGES) break
            val file = runCatching { copy(context.contentResolver, uri) }.getOrNull() ?: continue
            _images.update { it + file }
            added++
        }
        return added
    }

    // Assigned to a slot: off the tray, but the file stays until the builder is done
    fun take(file: File) = _images.update { it - file }

    fun discard(file: File) {
        take(file)
        file.delete()
    }

    // The builder is done with every image, assigned or not
    fun clear() {
        _images.value = emptyList()
        dir.deleteRecursively()
    }

    private fun copy(resolver: ContentResolver, uri: Uri): File? {
        // Only what another app shares with us: never a file path, never our own FileProvider
        if (uri.scheme != ContentResolver.SCHEME_CONTENT || uri.authority == "${context.packageName}.files") return null
        val file = File(dir, UUID.randomUUID().toString())
        val ok = resolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    if (total > MAX_BYTES) return@use false
                    out.write(buffer, 0, n)
                }
                true
            }
        } == true
        // A real image of a sane size, judged from its header without decoding the pixels
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        if (ok) BitmapFactory.decodeFile(file.path, bounds)
        if (!ok || bounds.outWidth <= 0 || bounds.outHeight <= 0 || maxOf(bounds.outWidth, bounds.outHeight) > MAX_SIDE) {
            file.delete()
            return null
        }
        return file
    }

    private companion object {
        const val DIR = "inbox"
        const val MAX_IMAGES = 16
        const val MAX_BYTES = 25L * 1024 * 1024
        const val MAX_SIDE = 8192
    }
}
