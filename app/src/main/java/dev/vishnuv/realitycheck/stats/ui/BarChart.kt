package dev.vishnuv.realitycheck.stats.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import dev.vishnuv.realitycheck.stats.niceCeiling
import dev.vishnuv.realitycheck.ui.theme.RcTheme

/**
 * One bar per day with round gridlines and an optional dashed [limit] line.
 * Tap or drag across the bars to pick a day; the picked bar is solid, the rest are faded.
 * Bars above [limit] use the danger color.
 */
@Composable
fun BarChart(
    values: List<Float>,
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    axisLabel: (Float) -> String,
    description: String,
    modifier: Modifier = Modifier,
    limit: Float? = null,
) {
    val c = RcTheme.colors
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = c.textSecondary)
    val count = values.size
    val select by rememberUpdatedState(onSelect)
    // Bars grow in whenever the data changes, e.g. switching Week and Month.
    // Static previews never run effects, so they start fully grown.
    val inspection = LocalInspectionMode.current
    val grow = remember { Animatable(if (inspection) 1f else 0f) }
    LaunchedEffect(values) {
        if (inspection) return@LaunchedEffect
        grow.snapTo(0f)
        grow.animateTo(1f, tween(450))
    }

    fun indexAt(x: Float, width: Float, axisWidth: Float) =
        ((x / (width - axisWidth)) * count).toInt().coerceIn(0, count - 1)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(200.dp)
            .semantics { contentDescription = description }
            .pointerInput(count) {
                detectTapGestures { select(indexAt(it.x, size.width.toFloat(), AxisWidth.toPx())) }
            }
            .pointerInput(count) {
                detectHorizontalDragGestures { change, _ ->
                    select(indexAt(change.position.x, size.width.toFloat(), AxisWidth.toPx()))
                }
            }
    ) {
        if (count == 0) return@Canvas
        val axisWidth = AxisWidth.toPx()
        val labelHeight = 22.dp.toPx()
        val top = 8.dp.toPx()
        val plotWidth = size.width - axisWidth
        val plotBottom = size.height - labelHeight
        val plotHeight = plotBottom - top
        val max = niceCeiling(maxOf(values.max(), limit ?: 0f))
        fun y(v: Float) = plotBottom - plotHeight * (v / max)

        // Gridlines at 0, half and the top, labelled on the right
        listOf(0f, max / 2, max).forEach { v ->
            drawLine(c.border, Offset(0f, y(v)), Offset(plotWidth, y(v)), strokeWidth = 1.dp.toPx())
            drawLabel(measurer, axisLabel(v), labelStyle, Offset(plotWidth + 6.dp.toPx(), y(v)), centerX = false)
        }

        val slot = plotWidth / count
        val barWidth = (slot * if (count > 10) 0.6f else 0.5f).coerceAtMost(28.dp.toPx())
        val radius = CornerRadius(minOf(barWidth / 2, 6.dp.toPx()))
        values.forEachIndexed { i, v ->
            val over = limit != null && v > limit
            val base = if (over) c.danger else c.ink
            val color = if (i == selected) base else base.copy(alpha = if (c.isDark) 0.35f else 0.22f)
            val left = slot * i + (slot - barWidth) / 2
            // Empty days keep a small stub so every day is visible and tappable
            val height = maxOf(plotHeight * (v / max) * grow.value, 2.dp.toPx())
            drawRoundRect(color, Offset(left, plotBottom - height), Size(barWidth, height), radius)
            if (labels[i].isNotEmpty()) {
                val style = if (i == selected) labelStyle.copy(color = c.textPrimary) else labelStyle
                drawLabel(measurer, labels[i], style, Offset(left + barWidth / 2, plotBottom + labelHeight / 2), centerX = true)
            }
        }

        if (limit != null && limit > 0f) {
            drawLine(
                c.danger,
                Offset(0f, y(limit)),
                Offset(plotWidth, y(limit)),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
            )
        }
    }
}

private val AxisWidth = 44.dp

private fun DrawScope.drawLabel(measurer: TextMeasurer, text: String, style: TextStyle, at: Offset, centerX: Boolean) {
    val layout = measurer.measure(text, style)
    val x = if (centerX) at.x - layout.size.width / 2f else at.x
    drawText(layout, topLeft = Offset(x.coerceIn(0f, size.width - layout.size.width), at.y - layout.size.height / 2f))
}
