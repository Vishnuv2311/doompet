package dev.vishnuv.realitycheck.ui.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.min

// The arrow on the "Tap to throw" pill: the mockup's ARROW svg (viewBox 256 x 96), drawn at the size given.
// Art colours, the same in both themes.
private val Shaft = Color(0xFF9B7455)
private val Head = Color(0xFFE2E8EE)
private val Fletching = Color(0xFFC96570)
private val Outline = Color(0xFF39414C)

private const val VIEW_W = 256f
private const val VIEW_H = 96f

@Composable
fun ThrowArrow(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        // Fitted inside the box and centred, as an svg does
        val scale = min(size.width / VIEW_W, size.height / VIEW_H)
        val dx = (size.width - VIEW_W * scale) / 2f
        val dy = (size.height - VIEW_H * scale) / 2f
        withTransform({
            translate(dx, dy)
            scale(scale, scale, pivot = Offset.Zero)
        }) { drawArrow() }
    }
}

// In viewBox units: the transform scales the strokes too
private fun DrawScope.drawArrow() {
    // Shaft
    drawRoundRect(Shaft, topLeft = Offset(40f, 42f), size = Size(168f, 12f), cornerRadius = CornerRadius(6f))
    drawRoundRect(Outline, topLeft = Offset(40f, 42f), size = Size(168f, 12f), cornerRadius = CornerRadius(6f), style = Stroke(5f))
    // Head
    val head = Path().apply {
        moveTo(250f, 48f); lineTo(192f, 21f); lineTo(204f, 48f); lineTo(192f, 75f); close()
    }
    drawPath(head, Head)
    drawPath(head, Outline, style = Stroke(6f, join = StrokeJoin.Round))
    // Fletching: two feathers
    val feathers = Path().apply {
        moveTo(64f, 44f); lineTo(44f, 17f); lineTo(8f, 17f); lineTo(30f, 44f); close()
        moveTo(64f, 52f); lineTo(44f, 79f); lineTo(8f, 79f); lineTo(30f, 52f); close()
    }
    drawPath(feathers, Fletching)
    drawPath(feathers, Outline, style = Stroke(5f, join = StrokeJoin.Round))
}
