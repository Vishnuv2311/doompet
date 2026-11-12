package dev.vishnuv.realitycheck.ui.record

import dev.vishnuv.realitycheck.util.plural
import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.util.text
import dev.vishnuv.realitycheck.R
import androidx.compose.ui.res.stringResource
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vishnuv.realitycheck.overlay.SceneStills
import dev.vishnuv.realitycheck.overlay.StillKind
import dev.vishnuv.realitycheck.data.ReelDay
import dev.vishnuv.realitycheck.ui.components.RcCard
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcIconButton
import dev.vishnuv.realitycheck.ui.components.RcLargeTitle
import dev.vishnuv.realitycheck.ui.components.RcTopBar
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.Manrope
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import java.time.LocalDate
import java.time.format.TextStyle as DayStyle
import kotlin.math.roundToInt

// The record: 28 days of the pet's faces, each with its date and reel count, the longest run, the worst app and
// this week against the limit. Option C's `stats` in the mockup; the date and count pill are option B with E2 of
// .agent/record/site (owner's pick, 2026-11-10).

private val CellGap = 6.dp
private val CellShape = RoundedCornerShape(12.dp)
private val PillShape = RoundedCornerShape(percent = 50)

@Composable
fun RecordScreen(onBack: () -> Unit, model: RecordViewModel = hiltViewModel()) {
    val record by model.record.collectAsStateWithLifecycle()
    val faces by model.faces.collectAsStateWithLifecycle()
    // The day is read again on every resume, so a record left open over midnight moves on
    LifecycleResumeEffect(Unit) {
        model.resumed()
        onPauseOrDispose {}
    }
    val r = record
    if (r == null) {
        Box(Modifier.fillMaxSize().background(RcTheme.colors.background))
        return
    }
    RecordContent(r, faces, model::setCellPx, onBack)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecordContent(record: Record, faces: DayFaces?, onCellPx: (Int) -> Unit, onBack: () -> Unit) {
    val c = RcTheme.colors
    // Record's figures are computed on every read, so read each once per record
    val survived = remember(record) { survivedLine(record) }
    val legend = remember(record) { notWatchingLegend(record) }
    val longest = remember(record) { record.longestSurvival }
    val offender = remember(record) { offenderLabel(record) }
    val total = remember(record) { record.weekTotal }
    val weekText = remember(record) { weekLine(record) }
    val week = remember(record) { record.week }
    val chartText = remember(record) {
        // The days themselves are the grid's last seven cells; reading them again here would say each twice
        str(R.string.record_reels_per_day_this_week, record.todayLimit)
    }
    Column(Modifier.fillMaxSize().background(c.background).safeDrawingPadding()) {
        RcTopBar(
            title = "",
            navigation = { RcIconButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back), onBack) },
        )
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth()) {
                RcLargeTitle(stringResource(R.string.record_the_record))
                Spacer(Modifier.height(16.dp))
                Column(Modifier.padding(horizontal = RcDimens.ScreenPadding)) {
                    RcCard(Modifier.fillMaxWidth()) {
                        // Side by side while they fit, stacked when they don't (large fonts)
                        FlowRow(
                            Modifier.fillMaxWidth().padding(bottom = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(stringResource(R.string.record_last_4_weeks), Modifier.padding(end = 12.dp).semantics { heading() }, style = ts(16, 22, FontWeight.SemiBold), color = c.textPrimary)
                            Text(survived, style = ts(15, 20, FontWeight.Bold, tnum = true), color = c.textPrimary)
                        }
                        DayGrid(record, faces, onCellPx)
                        if (legend != null) {
                            Text(legend, Modifier.padding(top = 12.dp), style = ts(12, 16, FontWeight.Medium), color = c.textSecondary)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Tile(stringResource(R.string.record_longest_survival), Modifier.weight(1f).fillMaxHeight()) {
                            Text(
                                buildAnnotatedString {
                                    append(longest.toString())
                                    withStyle(SpanStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp, color = c.textSecondary)) {
                                        append(if (longest == 1) stringResource(R.string.record_day) else stringResource(R.string.record_days))
                                    }
                                },
                                style = ts(26, 30, FontWeight.ExtraBold, spacing = -0.6, tnum = true),
                                color = c.textPrimary,
                            )
                        }
                        Tile(stringResource(R.string.record_biggest_offender), Modifier.weight(1f).fillMaxHeight()) {
                            Text(
                                offender,
                                style = ts(20, 30, FontWeight.ExtraBold, spacing = -0.3),
                                color = c.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    RcCard(Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.record_this_week), Modifier.semantics { heading() }, style = ts(13, 18, FontWeight.Medium), color = c.textSecondary)
                        Text(
                            buildAnnotatedString {
                                append(total.toString())
                                withStyle(SpanStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp)) { append(text(plural(R.plurals.record_reels, total))) }
                            },
                            Modifier.padding(top = 2.dp),
                            style = ts(40, 46, FontWeight.ExtraBold, spacing = -1.0, tnum = true),
                            color = c.textPrimary,
                        )
                        Text(weekText, style = ts(14, 20, FontWeight.Medium, tnum = true), color = c.textSecondary)
                        Box(Modifier.padding(top = 18.dp)) {
                            WeekChart(week, RecordColors.barPast(c), chartText)
                        }
                        if (record.perApp.isNotEmpty()) {
                            Spacer(Modifier.height(16.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                record.perApp.forEach { app ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Text(feedLabel(app.packageName), Modifier.weight(1f), style = ts(14, 20, FontWeight.Medium, tnum = true), color = c.textSecondary)
                                        Text(app.count.toString(), style = ts(14, 20, FontWeight.SemiBold, tnum = true), color = c.textPrimary)
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

private fun ts(size: Int, line: Int, weight: FontWeight, spacing: Double = 0.0, tnum: Boolean = false) = TextStyle(
    fontFamily = Manrope,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = spacing.sp,
    fontFeatureSettings = if (tnum) "tnum" else null,
)

@Composable
private fun Tile(label: String, modifier: Modifier, value: @Composable () -> Unit) {
    RcCard(modifier, contentPadding = PaddingValues(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 16.dp)) {
        Text(label, style = ts(13, 18, FontWeight.Medium), color = RcTheme.colors.textSecondary)
        Spacer(Modifier.height(6.dp))
        value()
    }
}

// Seven columns of weekday letters, then the days oldest first; the cell's width goes to the model so it
// can decode the faces at that size
@Composable
private fun DayGrid(record: Record, faces: DayFaces?, onCellPx: (Int) -> Unit) {
    val c = RcTheme.colors
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val cellPx = with(density) { ((maxWidth - CellGap * 6) / 7).roundToPx() }
        LaunchedEffect(cellPx) { if (cellPx > 0) onCellPx(cellPx) }
        val locale = LocalConfiguration.current.locales[0]
        Column(verticalArrangement = Arrangement.spacedBy(CellGap)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(CellGap)) {
                record.days.take(7).forEach { d ->
                    Text(
                        d.date.dayOfWeek.getDisplayName(DayStyle.NARROW, locale),
                        // Every cell names its own weekday, so the letters would only be seven stops of noise
                        Modifier.weight(1f).padding(bottom = 2.dp).clearAndSetSemantics {},
                        style = ts(11, 14, FontWeight.SemiBold),
                        color = c.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            record.days.chunked(7).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(CellGap)) {
                    row.forEach { d -> DayCell(d, faces, Modifier.weight(1f)) }
                    repeat(7 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

private val GreyFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

private val DateStyle = TextStyle(
    fontFamily = Manrope,
    fontWeight = FontWeight.Bold,
    fontSize = 9.5.sp,
    lineHeight = 12.sp,
    fontFeatureSettings = "tnum",
)

private val PillStyle = TextStyle(
    fontFamily = Manrope,
    fontWeight = FontWeight.ExtraBold,
    fontSize = 10.5.sp,
    lineHeight = 14.sp,
    letterSpacing = (-0.2).sp,
    fontFeatureSettings = "tnum",
)

// A tile is a seventh of the card, so its date and count stop growing at this font scale; TalkBack reads both
private const val TILE_FONT_SCALE = 1.2f

@Composable
private fun CappedFontScale(max: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    if (density.fontScale <= max) content()
    else CompositionLocalProvider(LocalDensity provides Density(density.density, max), content = content)
}

@Composable
private fun DayCell(day: RecordDay, faces: DayFaces?, modifier: Modifier) {
    val c = RcTheme.colors
    val kind = faceKindOf(day)
    val fill = when (kind) {
        FaceKind.UNTRACKED -> null
        FaceKind.NOT_WATCHING -> RecordColors.dayAway(c)
        FaceKind.ALIVE -> RecordColors.day(c)
        FaceKind.DEAD -> RecordColors.dayDead(c)
    }
    // Stills are read on the main thread, here in composition. A day away shows the intact stage, greyed.
    val image: ImageBitmap? = when (kind) {
        FaceKind.UNTRACKED -> null
        FaceKind.NOT_WATCHING -> faces?.still(0, day.limit)
        else -> faces?.still(day.count, day.limit)
    }
    val crop = faces?.let { faceCrop(it.kind, kind == FaceKind.DEAD) } ?: ALIVE_CROP
    val description = remember(day) { dayDescription(day) }
    Box(
        modifier
            .aspectRatio(1f)
            .clip(CellShape)
            .then(if (fill != null) Modifier.background(fill) else Modifier.border(1.dp, c.border, CellShape))
            .clearAndSetSemantics { contentDescription = description },
    ) {
        if (image != null) {
            Canvas(Modifier.fillMaxSize()) {
                val w = image.width
                val h = image.height
                drawImage(
                    image,
                    srcOffset = IntOffset((crop.left * w).roundToInt(), (crop.top * h).roundToInt()),
                    srcSize = IntSize(((crop.right - crop.left) * w).roundToInt(), ((crop.bottom - crop.top) * h).roundToInt()),
                    dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                    alpha = if (kind == FaceKind.NOT_WATCHING) 0.4f else 1f,
                    colorFilter = if (kind == FaceKind.NOT_WATCHING) GreyFilter else null,
                    filterQuality = FilterQuality.Medium,
                )
            }
        }
        CappedFontScale(TILE_FONT_SCALE) {
            Text(
                day.date.dayOfMonth.toString(),
                Modifier.align(Alignment.TopStart).padding(start = 5.dp, top = 3.dp),
                style = DateStyle,
                color = RecordColors.date(c),
                maxLines = 1,
                softWrap = false,
            )
            val badge = countBadgeOf(day)
            if (badge != CountBadge.NONE) {
                val (pill, number) = when (badge) {
                    CountBadge.OVER -> c.danger to RecordColors.onOver(c)
                    CountBadge.TODAY -> c.selected to c.onSelected
                    else -> RecordColors.pill(c) to c.textPrimary
                }
                Text(
                    day.count.toString(),
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 3.dp)
                        .clip(PillShape)
                        .background(pill)
                        .padding(horizontal = 5.dp),
                    style = PillStyle,
                    color = number,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        if (day.isToday) {
            Canvas(Modifier.fillMaxSize()) {
                val ring = 2.dp.toPx()
                drawRoundRect(
                    color = c.ring,
                    topLeft = Offset(ring / 2, ring / 2),
                    size = Size(size.width - ring, size.height - ring),
                    cornerRadius = CornerRadius(12.dp.toPx() - ring / 2),
                    style = Stroke(ring),
                )
            }
        }
    }
}

// ---- Previews ----

// A cream face with dark eyes, the same for every stage: enough to see the crop, the cell and the greying
private fun previewFaces(): DayFaces {
    val bitmap = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = 0xFFF3E6D6.toInt()
    canvas.drawCircle(100f, 120f, 62f, paint)
    paint.color = 0xFF2B211C.toInt()
    canvas.drawCircle(80f, 112f, 7f, paint)
    canvas.drawCircle(120f, 112f, 7f, paint)
    return DayFaces(SceneStills(StillKind.PET, null, List(16) { bitmap }))
}

private val PREVIEW_TODAY = LocalDate.of(2026, 11, 3)

// 28 days ending Tue 3 Nov: 19 survived, and a week of 169 reels with Instagram 104
private fun mockupRows(skip: Set<String> = emptySet()): List<ReelDay> {
    val ig = "com.instagram.android"
    val yt = "com.google.android.youtube"
    val earlier = listOf(14, 22, 35, 18, 27, 31, 9, 16, 41, 24, 12, 29, 33, 20, 17, 38, 26, 11, 23, 15, 30)
    val rows = ArrayList<ReelDay>()
    earlier.forEachIndexed { i, n ->
        val day = PREVIEW_TODAY.minusDays((27 - i).toLong()).toString()
        if (day in skip) return@forEachIndexed
        rows += ReelDay(day, ig, n * 3 / 5)
        rows += ReelDay(day, yt, n - n * 3 / 5)
    }
    // Wed 28 Oct to Tue 3 Nov: Instagram, then YouTube
    val week = listOf(12 to 7, 19 to 12, 12 to 7, 15 to 10, 28 to 17, 7 to 5, 11 to 7)
    week.forEachIndexed { i, (a, b) ->
        val day = PREVIEW_TODAY.minusDays((6 - i).toLong()).toString()
        rows += ReelDay(day, ig, a)
        rows += ReelDay(day, yt, b)
    }
    return rows
}

private fun mockupRecord(away: Boolean = false): Record {
    val skip = if (away) setOf("2026-10-14", "2026-10-15", "2026-10-22") else emptySet()
    return record(PREVIEW_TODAY, mockupRows(skip), emptySet(), "2026-10-07", limitOn = { 30 })
}

private fun firstDayRecord() = record(PREVIEW_TODAY, emptyList(), emptySet(), null, limitOn = { 30 })

// Three-digit counts on the narrowest tiles
private fun heavyRecord() = record(PREVIEW_TODAY, mockupRows().map { it.copy(count = it.count * 5) }, emptySet(), "2026-10-07", limitOn = { 120 })

@Composable
private fun PreviewRecord(record: Record, dark: Boolean) = DoomPetTheme(darkTheme = dark) {
    RecordContent(record, previewFaces(), onCellPx = {}, onBack = {})
}

@Preview(name = "Mockup, light", widthDp = 390, heightDp = 1100)
@Composable
private fun MockupLight() = PreviewRecord(mockupRecord(), dark = false)

@Preview(name = "Mockup, dark", widthDp = 390, heightDp = 1100)
@Composable
private fun MockupDark() = PreviewRecord(mockupRecord(), dark = true)

@Preview(name = "First day, light", widthDp = 390, heightDp = 1100)
@Composable
private fun FirstDayLight() = PreviewRecord(firstDayRecord(), dark = false)

@Preview(name = "First day, dark", widthDp = 390, heightDp = 1100)
@Composable
private fun FirstDayDark() = PreviewRecord(firstDayRecord(), dark = true)

@Preview(name = "Not watching, light", widthDp = 390, heightDp = 1100)
@Composable
private fun NotWatchingLight() = PreviewRecord(mockupRecord(away = true), dark = false)

@Preview(name = "Not watching, dark", widthDp = 390, heightDp = 1100)
@Composable
private fun NotWatchingDark() = PreviewRecord(mockupRecord(away = true), dark = true)

@Preview(name = "Small, big font", widthDp = 360, heightDp = 640, fontScale = 1.3f)
@Composable
private fun SmallBigFont() = PreviewRecord(mockupRecord(away = true), dark = false)

@Preview(name = "Heavy, small", widthDp = 360, heightDp = 900)
@Composable
private fun HeavySmall() = PreviewRecord(heavyRecord(), dark = false)

@Preview(name = "Landscape", widthDp = 800, heightDp = 360)
@Composable
private fun Landscape() = PreviewRecord(mockupRecord(), dark = true)
