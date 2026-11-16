package dev.vishnuv.realitycheck.ui.builder

import android.content.ContentResolver
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.annotation.WorkerThread
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.pack.ZipImages
import dev.vishnuv.realitycheck.util.ForeignReads
import dev.vishnuv.realitycheck.util.isSharedByAnotherApp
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

// Pictures handed to DoomPet from other apps (shared from ChatGPT, pasted, picked, or inside a zip) wait here until
// the user saves their scene. They are copied right away: a shared URI's read grant ends with the activity that
// received it. Everything here is untrusted until it is decoded and re-encoded. They live on disk, so pictures that
// arrive while the app is closed are still there. Files are named by arrival, so their order survives a restart.
@Singleton
class ImageInbox @Inject constructor(@ApplicationContext private val context: Context) {
    private val dir = File(context.cacheDir, DIR)
    private val planFile = File(context.cacheDir, PLAN)
    // A copy cut short by the app dying is left as incoming-…: never shown, and gone here
    private val _images = MutableStateFlow(
        dir.listFiles { f -> f.isFile }.orEmpty().filter { f -> f.name.startsWith(INCOMING).also { if (it) f.delete() }.not() }.sortedBy { it.name },
    )
    val images = _images.asStateFlow()
    // A scene plan that came in the last zip added, if it had one
    private val _plan = MutableStateFlow(planFile.takeIf { it.isFile }?.readText())
    val plan = _plan.asStateFlow()

    private var next = (_images.value.mapNotNull { it.name.substringBefore('-').toIntOrNull() }.maxOrNull() ?: 0) + 1

    // Returns how many pictures came in, a zip's counted one by one. Another app's provider may never answer, so
    // each copy has READ_TIMEOUT_MS; and all the waiting pictures together stay under MAX_TOTAL_BYTES.
    suspend fun add(uris: List<Uri>): Int = withContext(Dispatchers.IO) {
        dir.mkdirs()
        var added = 0
        for (uri in uris.take(MAX_IMAGES)) {
            val used = _images.value.sumOf { it.length() }
            if (_images.value.size >= MAX_IMAGES || used >= MAX_TOTAL_BYTES) break
            val target = File(dir, "$INCOMING${UUID.randomUUID()}")
            val copied = withTimeoutOrNull(READ_TIMEOUT_MS) {
                runInterruptible(ForeignReads) { runCatching { copy(context.contentResolver, uri, target, minOf(MAX_BYTES, MAX_TOTAL_BYTES - used)) }.getOrNull() }
            } == true
            if (!copied) {
                target.delete()
                continue
            }
            added += if (isZip(target)) unzip(target) else keep(target)
        }
        added
    }

    fun discard(file: File) {
        _images.update { it - file }
        file.delete()
    }

    // The builder is done with every picture, and with any plan
    fun clear() {
        _images.value = emptyList()
        _plan.value = null
        dir.deleteRecursively()
        planFile.delete()
    }

    // A picture of a sane size, judged from its header without decoding the pixels, under its arrival name. Shares
    // and picks can arrive at once, so naming is one at a time.
    @Synchronized
    private fun keep(file: File): Int {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0 || maxOf(bounds.outWidth, bounds.outHeight) > MAX_SIDE) {
            file.delete()
            return 0
        }
        val named = File(dir, "%06d-%s".format(next++, UUID.randomUUID().toString().take(8)))
        if (!file.renameTo(named)) {
            file.delete()
            return 0
        }
        _images.update { it + named }
        return 1
    }

    // A zip's pictures, in its own order, and its plan, which replaces any earlier one
    private fun unzip(zip: File): Int {
        val contents = zip.inputStream().buffered().use { ZipImages.read(it) }
        zip.delete()
        if (contents == null) return 0
        _plan.value = contents.plan
        if (contents.plan != null) planFile.writeText(contents.plan) else planFile.delete()
        var added = 0
        for (bytes in contents.images) {
            if (_images.value.size >= MAX_IMAGES) break
            val file = File(dir, "$INCOMING${UUID.randomUUID()}")
            file.writeBytes(bytes)
            added += keep(file)
        }
        return added
    }

    private fun isZip(file: File): Boolean {
        val head = ByteArray(4)
        val n = file.inputStream().use { it.read(head) }
        return n == 4 && ZipImages.isZip(head)
    }

    @WorkerThread
    private fun copy(resolver: ContentResolver, uri: Uri, file: File, maxBytes: Long): Boolean {
        // Only what another app shares with us: never a file path, never our own FileProvider
        if (!isSharedByAnotherApp(uri.scheme, uri.authority, context.packageName)) return false
        return resolver.openInputStream(uri)?.use { input ->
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
    }

    private companion object {
        const val DIR = "inbox"
        const val PLAN = "inbox_plan.json"
        const val INCOMING = "incoming-"
        const val MAX_IMAGES = 300
        // A zip of 18 large PNGs runs to tens of MB
        const val MAX_BYTES = 128L * 1024 * 1024
        const val MAX_TOTAL_BYTES = 512L * 1024 * 1024
        const val READ_TIMEOUT_MS = 30_000L
        const val MAX_SIDE = 8192
    }
}
