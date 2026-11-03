package dev.vishnuv.realitycheck.blockscreen

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.File
import java.io.IOException
import java.io.InputStream

/** The largest picked picture the editor takes; anything bigger is refused before it is decoded. */
const val MAX_PHOTO_BYTES = 64L * 1024 * 1024

class PhotoTooLarge : IOException("Picture too large")

/**
 * Copies a picked picture into [out] as a JPEG (quality 85) whose long side is at most [maxSide], so the
 * design never holds a content URI. The stream is first copied to a file beside [out] (at most [maxBytes],
 * else [PhotoTooLarge]), so the whole picture is never held in memory; it is then decoded from that file with
 * a power-of-two sample size read from its bounds. The photo's EXIF orientation is applied, since the JPEG
 * written carries none. Throws if the stream isn't an image or the JPEG can't be written, and then leaves no
 * file behind. The caller catches [OutOfMemoryError] too.
 */
fun importPhoto(input: InputStream, out: File, maxSide: Int = 1600, maxBytes: Long = MAX_PHOTO_BYTES) {
    val source = File(out.path + ".pick")
    try {
        copyCapped(input, source, maxBytes)
        writeJpeg(source, out, maxSide)
    } catch (e: Throwable) {
        out.delete()
        throw e
    } finally {
        source.delete()
    }
}

/** Copies [input] into [out] and closes it; past [max] bytes it throws [PhotoTooLarge] and deletes [out]. */
fun copyCapped(input: InputStream, out: File, max: Long = MAX_PHOTO_BYTES) {
    out.parentFile?.mkdirs()
    try {
        input.use { src ->
            out.outputStream().use { dst ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val n = src.read(buffer)
                    if (n < 0) break
                    total += n
                    if (total > max) throw PhotoTooLarge()
                    dst.write(buffer, 0, n)
                }
            }
        }
    } catch (e: Throwable) {
        out.delete()
        throw e
    }
}

/** The power-of-two sample that keeps a [width] x [height] picture's long side at [maxSide] or more. */
fun importSampleSize(width: Int, height: Int, maxSide: Int): Int {
    var sample = 1
    while (maxOf(width, height) / (sample * 2) >= maxSide) sample *= 2
    return sample
}

/** Decodes [file] with its bounds read first, so the long side comes out under twice [maxSide]; null if it isn't an image. */
fun decodeBounded(file: File, maxSide: Int = 1600): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val options = BitmapFactory.Options().apply { inSampleSize = importSampleSize(bounds.outWidth, bounds.outHeight, maxSide) }
    return BitmapFactory.decodeFile(file.path, options)
}

private fun writeJpeg(source: File, out: File, maxSide: Int) {
    val decoded = decodeBounded(source, maxSide) ?: throw IllegalArgumentException("Not an image")
    var scaled: Bitmap? = null
    try {
        val longSide = maxOf(decoded.width, decoded.height)
        val matrix = orientation(source)
        if (longSide > maxSide) matrix.postScale(maxSide.toFloat() / longSide, maxSide.toFloat() / longSide)
        val upright = if (matrix.isIdentity) decoded else Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        scaled = upright
        out.parentFile?.mkdirs()
        val written = out.outputStream().use { upright.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        if (!written) throw IOException("JPEG not written")
    } finally {
        if (scaled != null && scaled !== decoded) scaled.recycle()
        decoded.recycle()
    }
}

// The matrix that turns the pixels upright, from the EXIF tag; identity for no tag or a file that has none
private fun orientation(file: File): Matrix {
    val tag = runCatching {
        ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    return Matrix().apply {
        when (tag) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { postRotate(90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { postRotate(270f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
        }
    }
}
