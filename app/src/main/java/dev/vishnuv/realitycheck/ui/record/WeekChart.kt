package dev.vishnuv.realitycheck.ui.record

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import java.time.format.TextStyle as DayStyle

/** Rounds [max] up to 1, 2, 2.5 or 5 times a power of ten, so the axis has round numbers. */
fun niceCeiling(max: Float): Float {
    if (max <= 0f) return 1f
    var magnitude = 1f
    while (magnitude * 10 < max) magnitude *= 10
    while (magnitude > max) magnitude /= 10
    return listOf(1f, 2f, 2.5f, 5f, 10f).first { it * magnitude >= max } * magnitude
}

// The top of the bars: room for the biggest count and the highest limit, and never less than 10
fun hasBar(d: RecordDay): Boolean = d.tracked && !d.notWatching

fun chartTop(week: List<RecordDay>): Float {
    val most = maxOf(week.maxOfOrNull { it.count } ?: 0, week.maxOfOrNull { it.limit } ?: 0)
    return niceCeiling(maxOf(10, most).toFloat())
}

private val ChartHeight = 170.dp
private val Gutter = 30.dp
private val DayRow = 22.dp
private val SlotGap = 14.dp
private val StubHeight = 4.dp
private val TopRadius = 8.dp
private val BottomRadius = 4.dp

/**
 * Seven bars, one per day, oldest first and today last, against a dashed line at each day's own limit.
 * Today's bar is [selected][dev.vishnuv.realitycheck.ui.theme.RcColors.selected] and the rest are [barPast].
 * A day that isn't tracked or isn't watched has no bar. The limit shows in the gutter, today's.
 */
@Composable
fun WeekChart(
    week: List<RecordDay>,
    barPast: Color,
    description: String,
    modifier: Modifier = Modifier,
) {
    val c = RcTheme.colors
    val measurer = rememberTextMeasurer()
    val limitStyle = remember(c.textSecondary) {
        TextStyle(
            color = c.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            fontFeatureSettings = "tnum",
        )
    }
    val dayStyle = remember(c.textSecondary) {
        TextStyle(color = c.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
    val todayStyle = remember(c.textPrimary) { dayStyle.copy(color = c.textPrimary) }
    val locale = LocalConfiguration.current.locales[0]
    val path = remember { Path() }
    val top = chartTop(week)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(ChartHeight)
            .semantics { contentDescription = description },
    ) {
        if (week.isEmpty()) return@Canvas
        val plotWidth = size.width - Gutter.toPx()
        val plotBottom = size.height - DayRow.toPx()
        val gap = SlotGap.toPx()
        val n = week.size
        val barWidth = (plotWidth - gap * (n - 1)) / n
        val pitch = barWidth + gap
        fun y(v: Int) = plotBottom - plotBottom * (v / top)

        week.forEachIndexed { i, d ->
            val left = pitch * i
            if (hasBar(d)) {
                val height = maxOf(plotBottom * (d.count / top), StubHeight.toPx())
                drawBar(
                    left = left,
                    topY = plotBottom - height,
                    width = barWidth,
                    height = height,
                    color = if (d.isToday) c.selected else barPast,
                    path = path,
                )
            }
            val letter = d.date.dayOfWeek.getDisplayName(DayStyle.NARROW, locale)
            drawCentered(measurer, letter, if (d.isToday) todayStyle else dayStyle, Offset(left + barWidth / 2, plotBottom + DayRow.toPx() / 2))
        }

        // One dashed segment across each day's slot, out to the middle of the gaps either side,
        // so one limit all week reads as a straight line. The dash starts where the line is, not at each segment.
        val dash = floatArrayOf(6.dp.toPx(), 4.dp.toPx())
        val period = dash.sum()
        week.forEachIndexed { i, d ->
            if (d.limit <= 0) return@forEachIndexed
            val from = if (i == 0) 0f else pitch * i - gap / 2
            val to = if (i == n - 1) plotWidth else pitch * (i + 1) - gap / 2
            drawLine(
                c.textSecondary,
                Offset(from, y(d.limit)),
                Offset(to, y(d.limit)),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(dash, from % period),
            )
        }

        val today = week.last()
        if (today.limit > 0) {
            val layout = measurer.measure(today.limit.toString(), limitStyle)
            val labelY = (y(today.limit) - layout.size.height / 2f).coerceIn(0f, size.height - layout.size.height)
            drawText(layout, topLeft = Offset(size.width - layout.size.width, labelY))
        }
    }
}

// Rounded tops and squarer bottoms. A stub too short for both radii shrinks them together, as CSS does.
private fun DrawScope.drawBar(left: Float, topY: Float, width: Float, height: Float, color: Color, path: Path) {
    val top = TopRadius.toPx()
    val bottom = BottomRadius.toPx()
    val scale = minOf(1f, height / (top + bottom), width / (2 * top))
    val t = CornerRadius(top * scale)
    val b = CornerRadius(bottom * scale)
    path.rewind()
    path.apply {
        addRoundRect(RoundRect(Rect(Offset(left, topY), Size(width, height)), t, t, b, b))
    }
    drawPath(path, color)
}

private fun DrawScope.drawCentered(measurer: TextMeasurer, text: String, style: TextStyle, at: Offset) {
    val layout = measurer.measure(text, style)
    val x = at.x - layout.size.width / 2f
    drawText(layout, topLeft = Offset(x.coerceIn(0f, size.width - layout.size.width), at.y - layout.size.height / 2f))
}
