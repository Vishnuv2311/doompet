package dev.vishnuv.realitycheck.ui.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.ui.home.spotlight

// The card as one picture, drawn off screen with android.graphics: one fixed look in both themes, nothing
// but what ObituaryCard holds and the site's address (no theme colours, no user data)
fun paintObituary(context: Context, card: ObituaryCard, pet: Bitmap): Bitmap {
    val out = Bitmap.createBitmap(CardSpec.width.toInt(), CardSpec.height.toInt(), Bitmap.Config.ARGB_8888)
    try {
        val canvas = Canvas(out)
        canvas.drawColor(CardSpec.edge.toArgb())

        val stops = spotlight(CardSpec.pool, CardSpec.edge, dark = true)
        val light = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                CardSpec.width / 2, CardSpec.lightCentreY, CardSpec.lightRadius,
                IntArray(stops.size) { stops[it].second.toArgb() },
                FloatArray(stops.size) { stops[it].first },
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, CardSpec.width, CardSpec.height, light)

        val left = (CardSpec.width - CardSpec.petSize) / 2
        canvas.drawBitmap(
            pet, null,
            RectF(left, CardSpec.petTop, left + CardSpec.petSize, CardSpec.petTop + CardSpec.petSize),
            Paint(Paint.FILTER_BITMAP_FLAG),
        )

        val face = ResourcesCompat.getFont(context, R.font.manrope) ?: Typeface.DEFAULT
        val textWidth = (CardSpec.width - 2 * CardSpec.pad).toInt()

        fun draw(text: String, size: Float, weight: Int, color: Int, align: Layout.Alignment, top: Float, lineHeight: Float?, maxLines: Int, tnum: Boolean = false): Int {
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = face
                textSize = size
                this.color = color
                fontVariationSettings = "'wght' $weight"
                if (tnum) fontFeatureSettings = "tnum"
            }
            val builder = StaticLayout.Builder.obtain(text, 0, text.length, paint, textWidth)
                .setAlignment(align)
                .setIncludePad(false)
                .setEllipsize(TextUtils.TruncateAt.END)
                .setMaxLines(maxLines)
            if (lineHeight != null) builder.setLineSpacing(lineHeight - (paint.fontMetrics.descent - paint.fontMetrics.ascent), 1f)
            val layout = builder.build()
            canvas.save()
            canvas.translate(CardSpec.pad, top)
            layout.draw(canvas)
            canvas.restore()
            return layout.height
        }

        val text = CardSpec.text.toArgb()
        val dim = CardSpec.textDim.toArgb()
        draw(card.heading, 36f, 700, text, Layout.Alignment.ALIGN_NORMAL, CardSpec.headerTop, null, 1)
        draw(card.date, 36f, 500, dim, Layout.Alignment.ALIGN_OPPOSITE, CardSpec.headerTop, null, 1, tnum = true)
        val titleHeight = draw(card.title, 64f, 800, text, Layout.Alignment.ALIGN_CENTER, CardSpec.titleTop, CardSpec.titleLineHeight, 2)
        draw(card.line, 40f, 600, text, Layout.Alignment.ALIGN_CENTER, CardSpec.titleTop + titleHeight + 28f, 52f, 2, tnum = true)
        // The footer mirrors the header: the name on the left, the address to type on the right
        draw("DoomPet", 36f, 800, dim, Layout.Alignment.ALIGN_NORMAL, CardSpec.footerTop, null, 1)
        draw(CardSpec.site, 36f, 700, text, Layout.Alignment.ALIGN_OPPOSITE, CardSpec.footerTop, null, 1)
        return out
    } catch (e: Throwable) {
        out.recycle()
        throw e
    }
}
