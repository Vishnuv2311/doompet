package dev.vishnuv.realitycheck.ui.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.data.SettingsRepository
import dev.vishnuv.realitycheck.overlay.DeadStill
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.scene.SceneRef
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

// Writes the card as a PNG in cacheDir/shared and hands it out through FileProvider
@Singleton
class ObituaryExporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val packs: PackStore,
    private val settings: SettingsRepository,
) {
    // Any failure, including one drawing the scene, leaves as an IOException; the caller says so and the user retries
    suspend fun export(ref: SceneRef, card: ObituaryCard, date: LocalDate): Uri {
        val framesShown = settings.framesShown(ref)
        return withContext(Dispatchers.Default) {
            try {
                val pet = DeadStill.render(context, ref, CardSpec.petSize.toInt(), packs, framesShown, card.count)
                val image = try {
                    paintObituary(context, card, pet)
                } finally {
                    pet.recycle()
                }
                try {
                    val dir = File(context.cacheDir, SHARED_DIR).apply { mkdirs() }
                    // Only an old card goes; a pack export waiting to be read stays
                    clearable(dir.list().orEmpty().toList(), OBITUARY_PREFIX, ".png", keep = null)
                        .forEach { File(dir, it).delete() }
                    val file = File(dir, obituaryFileName(date))
                    file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                } finally {
                    image.recycle()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                throw IOException("Couldn't write the obituary", e)
            }
        }
    }

    private companion object {
        const val SHARED_DIR = "shared"
    }
}

// Only the picture: no text, no subject. The clip data makes the chooser show it.
fun obituaryShareIntent(uri: Uri): Intent =
    Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri("", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
