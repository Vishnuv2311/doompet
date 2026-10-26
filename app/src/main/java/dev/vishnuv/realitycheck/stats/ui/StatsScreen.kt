package dev.vishnuv.realitycheck.stats.ui

import android.content.res.Configuration
import android.text.format.DateFormat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.doomscroll.ui.APP_NAMES
import dev.vishnuv.realitycheck.stats.StatsRange
import dev.vishnuv.realitycheck.ui.components.RcCard
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcIconCircle
import dev.vishnuv.realitycheck.ui.components.RcLargeTitle
import dev.vishnuv.realitycheck.ui.components.RcListRow
import dev.vishnuv.realitycheck.ui.components.RcPill
import dev.vishnuv.realitycheck.ui.components.RcSectionLabel
import dev.vishnuv.realitycheck.ui.components.rcContentWidth
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import dev.vishnuv.realitycheck.util.lastDays
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

@Composable
fun StatsScreen(viewModel: StatsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    StatsContent(state, onRangeChange = viewModel::setRange, onSelectApp = viewModel::selectApp)
}

@Composable
internal fun StatsContent(state: StatsUiState, onRangeChange: (StatsRange) -> Unit, onSelectApp: (String?) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RcTheme.colors.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .rcContentWidth()
            .padding(top = 24.dp, bottom = RcDimens.SectionGap),
    ) {
        RcLargeTitle(stringResource(R.string.stats_title))
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.padding(horizontal = RcDimens.ScreenPadding),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RcPill(stringResource(R.string.stats_week), selected = state.range == StatsRange.WEEK, onClick = { onRangeChange(StatsRange.WEEK) })
            RcPill(stringResource(R.string.stats_month), selected = state.range == StatsRange.MONTH, onClick = { onRangeChange(StatsRange.MONTH) })
        }
        if (state.days.isEmpty()) return@Column
        Spacer(Modifier.height(RcDimens.SectionGap))
        RcSectionLabel(stringResource(R.string.stats_reels))
        Spacer(Modifier.height(RcDimens.ItemGap))
        ReelsCard(state, Modifier.padding(horizontal = RcDimens.ScreenPadding))
        Spacer(Modifier.height(RcDimens.SectionGap))
        RcSectionLabel(stringResource(R.string.stats_app_usage))
        Spacer(Modifier.height(RcDimens.ItemGap))
        Column(
            modifier = Modifier.padding(horizontal = RcDimens.ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(RcDimens.ItemGap),
        ) {
            if (state.limitedApps.isEmpty()) {
                RcCard(Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.stats_no_limits), style = MaterialTheme.typography.bodyMedium, color = RcTheme.colors.textSecondary)
                }
            } else {
                UsageCard(state, onSelectApp)
                state.limitedApps.forEach { app ->
                    LimitedAppRow(app, state.days.size, selected = app.packageName == state.selectedApp) {
                        onSelectApp(if (app.packageName == state.selectedApp) null else app.packageName)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReelsCard(state: StatsUiState, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    val values = state.reelsPerDay
    // Today is picked whenever the range changes
    var selected by rememberSaveable(state.range) { mutableIntStateOf(values.lastIndex) }
    val total = values.sum()
    val picked = values.getOrElse(selected) { 0L }
    RcCard(modifier.fillMaxWidth()) {
        Text(dayName(state.days, selected), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        Text(
            pluralStringResource(R.plurals.stats_reels_count, picked.toInt(), picked.toInt()),
            style = MaterialTheme.typography.headlineMedium,
            color = c.textPrimary,
        )
        Text(
            stringResource(R.string.stats_reels_summary, total, (total.toFloat() / values.size).roundToLong()),
            style = MaterialTheme.typography.bodySmall,
            color = c.textSecondary,
        )
        Spacer(Modifier.height(16.dp))
        BarChart(
            values = values.map { it.toFloat() },
            labels = dayLabels(state.days),
            selected = selected,
            onSelect = { selected = it },
            axisLabel = { it.roundToLong().toString() },
            description = stringResource(R.string.stats_reels_chart, total),
        )
        if (state.reelsPerApp.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            state.reelsPerApp.forEach { (pkg, count) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    Text(APP_NAMES[pkg] ?: pkg, style = MaterialTheme.typography.bodySmall, color = c.textSecondary, modifier = Modifier.weight(1f))
                    Text(count.toString(), style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
                }
            }
        }
    }
}

@Composable
private fun UsageCard(state: StatsUiState, onSelectApp: (String?) -> Unit) {
    val c = RcTheme.colors
    val values = state.usagePerDay
    val app = state.selected
    var selected by rememberSaveable(state.range) { mutableIntStateOf(values.lastIndex) }
    val total = values.sum()
    RcCard(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RcPill(stringResource(R.string.stats_all_apps), selected = app == null, onClick = { onSelectApp(null) })
            state.limitedApps.forEach {
                RcPill(it.name, selected = it.packageName == state.selectedApp, onClick = { onSelectApp(it.packageName) })
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(dayName(state.days, selected), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        Text(formatDuration(values.getOrElse(selected) { 0L }), style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
        Text(
            stringResource(R.string.stats_usage_summary, formatDuration(total), formatDuration(total / values.size)),
            style = MaterialTheme.typography.bodySmall,
            color = c.textSecondary,
        )
        if (app != null) {
            val limitMillis = app.limitMinutes * 60_000L
            val overDays = app.perDay.count { it > limitMillis }
            Text(
                if (overDays == 0) stringResource(R.string.stats_within_limit, formatDuration(limitMillis))
                else pluralStringResource(R.plurals.stats_over_limit, overDays, formatDuration(limitMillis), overDays),
                style = MaterialTheme.typography.bodySmall,
                color = if (overDays > 0) c.danger else c.textSecondary,
            )
        }
        Spacer(Modifier.height(16.dp))
        // Plotted in minutes so the axis reads in round minutes and hours
        BarChart(
            values = values.map { it / 60_000f },
            labels = dayLabels(state.days),
            selected = selected,
            onSelect = { selected = it },
            axisLabel = { formatDuration((it * 60_000).roundToLong()) },
            description = stringResource(R.string.stats_usage_chart, formatDuration(total)),
            limit = app?.limitMinutes?.toFloat(),
        )
    }
}

@Composable
private fun LimitedAppRow(app: LimitedAppStats, days: Int, selected: Boolean, onClick: () -> Unit) {
    val icon = remember(app.packageName, app.icon) { app.icon?.toBitmap()?.asImageBitmap() }
    RcListRow(
        title = app.name,
        subtitle = stringResource(R.string.stats_app_row, formatDuration(app.total / days), formatDuration(app.limitMinutes * 60_000L)),
        leading = {
            RcIconCircle {
                if (icon != null) Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(26.dp))
            }
        },
        trailing = {
            Text(
                formatDuration(app.total),
                style = MaterialTheme.typography.titleSmall,
                color = if (selected) RcTheme.colors.textPrimary else RcTheme.colors.textSecondary,
            )
        },
        onClick = onClick,
    )
}

@Composable
private fun dayName(days: List<Long>, index: Int): String {
    val last = days.lastIndex
    return when (index) {
        last -> stringResource(R.string.stats_today)
        last - 1 -> stringResource(R.string.stats_yesterday)
        else -> {
            val locale = Locale.getDefault()
            SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), locale).format(Date(days[index]))
        }
    }
}

// A week labels every day by its initial; a month labels every seventh day by date, counting back from today
@Composable
private fun dayLabels(days: List<Long>): List<String> {
    val locale = LocalContext.current.resources.configuration.locales[0]
    return remember(days, locale) {
        if (days.size <= 7) {
            // java.time, not SimpleDateFormat: on a plain JVM (previews) the latter reads EEEEE as the full name
            val format = DateTimeFormatter.ofPattern("EEEEE", locale)
            days.map { format.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())) }
        } else {
            val format = SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "dMMM"), locale)
            days.mapIndexed { i, d -> if ((days.lastIndex - i) % 7 == 0) format.format(Date(d)) else "" }
        }
    }
}

private fun formatDuration(millis: Long): String {
    val minutes = millis / 60_000
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        else -> "${m}m"
    }
}

internal fun previewStats(range: StatsRange, withApps: Boolean, now: Long = System.currentTimeMillis()): StatsUiState {
    val days = lastDays(now, range.days)
    val reels = days.indices.map { i -> listOf(24L, 31, 12, 0, 45, 38, 19)[i % 7] }
    val apps = if (!withApps) emptyList() else listOf(
        LimitedAppStats(
            packageName = "com.instagram.android",
            name = "Instagram",
            icon = null,
            limitMinutes = 45,
            perDay = days.indices.map { i -> listOf(52L, 38, 61, 20, 47, 33, 70)[i % 7] * 60_000 },
        ),
        LimitedAppStats(
            packageName = "com.google.android.youtube",
            name = "YouTube",
            icon = null,
            limitMinutes = 60,
            perDay = days.indices.map { i -> listOf(35L, 80, 42, 55, 28, 64, 40)[i % 7] * 60_000 },
        ),
    )
    return StatsUiState(
        range = range,
        days = days,
        reelsPerDay = reels,
        reelsPerApp = listOf("com.instagram.android" to reels.sum() * 2 / 3, "com.google.android.youtube" to reels.sum() / 3),
        limitedApps = apps,
    )
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun StatsScreenPreview() {
    DoomPetTheme { StatsContent(previewStats(StatsRange.WEEK, withApps = true), onRangeChange = {}, onSelectApp = {}) }
}

@Preview(showBackground = true)
@Composable
private fun StatsMonthPreview() {
    val state = previewStats(StatsRange.MONTH, withApps = true).copy(selectedApp = "com.instagram.android")
    DoomPetTheme { StatsContent(state, onRangeChange = {}, onSelectApp = {}) }
}

@Preview(showBackground = true)
@Composable
private fun StatsNoLimitsPreview() {
    DoomPetTheme { StatsContent(previewStats(StatsRange.WEEK, withApps = false), onRangeChange = {}, onSelectApp = {}) }
}
