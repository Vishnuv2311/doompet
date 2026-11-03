package dev.vishnuv.realitycheck.blockscreen

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream

/**
 * Copies a picked picture into [out] as a JPEG (quality 85) whose long side is at most [maxSide], so the
 * design never holds a content URI. The picture is decoded with a power-of-two sample size first, so a
 * large photo is never held at full size. The photo's EXIF orientation is applied, since the JPEG written
 * carries none. Throws if the stream isn't an image.
 */
fun importPhoto(input: InputStream, out: File, maxSide: Int = 1600) {
    val bytes = input.use { it.readBytes() }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Not an image" }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        ?: throw IllegalArgumentException("Not an image")
    val longSide = maxOf(decoded.width, decoded.height)
    val matrix = orientation(bytes)
    if (longSide > maxSide) matrix.postScale(maxSide.toFloat() / longSide, maxSide.toFloat() / longSide)
    val scaled = if (matrix.isIdentity) decoded else Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
    out.parentFile?.mkdirs()
    out.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    if (scaled !== decoded) scaled.recycle()
    decoded.recycle()
}

// The matrix that turns the pixels upright, from the EXIF tag; identity for no tag or a file that has none
private fun orientation(bytes: ByteArray): Matrix {
    val tag = runCatching {
        ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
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
