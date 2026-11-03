package dev.vishnuv.realitycheck.blockscreen

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.InputStream

/**
 * Copies a picked picture into [out] as a JPEG (quality 85) whose long side is at most [maxSide], so the
 * design never holds a content URI. The picture is decoded with a power-of-two sample size first, so a
 * large photo is never held at full size. Throws if the stream isn't an image.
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
    val scaled = if (longSide > maxSide) {
        val f = maxSide.toFloat() / longSide
        Bitmap.createScaledBitmap(decoded, maxOf(1, (decoded.width * f).toInt()), maxOf(1, (decoded.height * f).toInt()), true)
    } else decoded
    out.parentFile?.mkdirs()
    out.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    if (scaled !== decoded) scaled.recycle()
    decoded.recycle()
}
