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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

// Frames handed to DoomPet from other apps (shared from ChatGPT, pasted, picked in bulk) wait here until the
// user saves their scene. They are copied right away: a shared URI's read grant ends with the activity that
// received it. Everything here is untrusted until FrameEncoder re-encodes it. They live on disk, so images
// that arrive while the app is closed are still there.
@Singleton
class ImageInbox @Inject constructor(@ApplicationContext private val context: Context) {
    private val dir = File(context.cacheDir, DIR)
    private val _images = MutableStateFlow(dir.listFiles { f -> f.isFile }.orEmpty().sortedBy { it.lastModified() })
    val images = _images.asStateFlow()

    // Returns how many of the URIs were usable images. Another app's provider may never answer, so each copy has
    // READ_TIMEOUT_MS; and all the waiting images together stay under MAX_TOTAL_BYTES of the phone's storage.
    suspend fun add(uris: List<Uri>): Int = withContext(Dispatchers.IO) {
        dir.mkdirs()
        var added = 0
        var used = _images.value.sumOf { it.length() }
        for (uri in uris.take(MAX_IMAGES)) {
            if (_images.value.size >= MAX_IMAGES || used >= MAX_TOTAL_BYTES) break
            val target = File(dir, UUID.randomUUID().toString())
            val cap = minOf(MAX_BYTES, MAX_TOTAL_BYTES - used)
            val file = withTimeoutOrNull(READ_TIMEOUT_MS) {
                runInterruptible { runCatching { copy(context.contentResolver, uri, target, cap) }.getOrNull() }
            }
            if (file == null) {
                target.delete()
                continue
            }
            used += file.length()
            _images.update { it + file }
            added++
        }
        added
    }

    fun discard(file: File) {
        _images.update { it - file }
        file.delete()
    }

    // The builder is done with every image
    fun clear() {
        _images.value = emptyList()
        dir.deleteRecursively()
    }

    @WorkerThread
    private fun copy(resolver: ContentResolver, uri: Uri, file: File, maxBytes: Long): File? {
        // Only what another app shares with us: never a file path, never our own FileProvider
        if (uri.scheme != ContentResolver.SCHEME_CONTENT || uri.authority == "${context.packageName}.files") return null
        val ok = resolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    if (total > maxBytes) return@use false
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
        const val MAX_IMAGES = 300
        const val MAX_BYTES = 25L * 1024 * 1024
        const val MAX_TOTAL_BYTES = 512L * 1024 * 1024
        const val READ_TIMEOUT_MS = 30_000L
        const val MAX_SIDE = 8192
    }
}
