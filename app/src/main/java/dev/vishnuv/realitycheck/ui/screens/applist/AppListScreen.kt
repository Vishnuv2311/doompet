package dev.vishnuv.realitycheck.ui.screens.applist

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.hilt.navigation.compose.hiltViewModel
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.data.model.AppInfo
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcIconButton
import dev.vishnuv.realitycheck.ui.components.RcIconCircle
import dev.vishnuv.realitycheck.ui.components.RcInkCard
import dev.vishnuv.realitycheck.ui.components.RcLargeTitle
import dev.vishnuv.realitycheck.ui.components.RcListRow
import dev.vishnuv.realitycheck.ui.components.RcProgressBar
import dev.vishnuv.realitycheck.ui.components.RcRadio
import dev.vishnuv.realitycheck.ui.components.RcSearchField
import dev.vishnuv.realitycheck.ui.components.RcSectionLabel
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import java.util.concurrent.TimeUnit

@Composable
fun AppListScreen(
    onAppClick: (String) -> Unit,
    viewModel: AppListViewModel = hiltViewModel()
) {
    val apps by viewModel.apps.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val sortOption by viewModel.sortOption.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()

    AppListScreenContent(
        apps = apps,
        searchQuery = searchQuery,
        sortOption = sortOption,
        isLoading = isLoading,
        onAppClick = onAppClick,
        onSearchQueryChanged = viewModel::onSearchQueryChanged,
        onSortOptionChanged = viewModel::onSortOptionChanged
    )
}

@Composable
fun AppListScreenContent(
    apps: List<AppInfo>,
    searchQuery: String,
    sortOption: SortOption,
    isLoading: Boolean,
    onAppClick: (String) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onSortOptionChanged: (SortOption) -> Unit
) {
    val filteredApps = remember(apps, searchQuery, sortOption) {
        val filtered = if (searchQuery.isEmpty()) {
            apps
        } else {
            apps.filter { it.name.contains(searchQuery, ignoreCase = true) || it.packageName.contains(searchQuery, ignoreCase = true) }
        }

        when (sortOption) {
            SortOption.USAGE -> filtered.sortedByDescending { it.usageTimeMillis }
            SortOption.NAME -> filtered.sortedBy { it.name.lowercase() }
        }
    }
    // Apps with a limit get the dark tiles at the top, like the reference's device grid
    val (limitedApps, otherApps) = remember(filteredApps) { filteredApps.partition { it.limitMinutes != null } }
    val c = RcTheme.colors

    // Side gaps instead of a narrower list, so the margins still scroll on wide windows
    BoxWithConstraints(Modifier.fillMaxSize().background(c.background)) {
        val sideGap = ((maxWidth - RcDimens.MaxContentWidth) / 2).coerceAtLeast(0.dp)
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = sideGap, top = 8.dp, end = sideGap, bottom = RcDimens.SectionGap)
        ) {
            item(key = "toolbar") {
                // Top padding lines the title up with the Doom Scroll tab's
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = RcDimens.ScreenPadding),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RcLargeTitle(stringResource(R.string.app_list_title), Modifier.weight(1f))
                    SortMenuButton(sortOption = sortOption, onSortOptionChanged = onSortOptionChanged)
                }
                Spacer(Modifier.height(20.dp))
                RcSearchField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChanged,
                    placeholder = stringResource(R.string.search_apps_placeholder),
                    modifier = Modifier.padding(horizontal = RcDimens.ScreenPadding)
                )
                Spacer(Modifier.height(RcDimens.SectionGap))
            }

            if (isLoading) {
                item(key = "loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 64.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = c.ink, strokeWidth = 3.dp, modifier = Modifier.size(32.dp))
                    }
                }
                return@LazyColumn
            }

            if (limitedApps.isNotEmpty()) {
                item(key = "limited_label") {
                    RcSectionLabel(stringResource(R.string.app_list_limited_section)) {
                        Text(
                            limitedApps.size.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            color = c.textSecondary
                        )
                    }
                    Spacer(Modifier.height(RcDimens.ItemGap))
                }
                items(limitedApps.chunked(2), key = { row -> "limited_" + row.first().packageName }) { row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = RcDimens.ScreenPadding)
                            .padding(bottom = RcDimens.ItemGap),
                        horizontalArrangement = Arrangement.spacedBy(RcDimens.ItemGap)
                    ) {
                        row.forEach { app ->
                            LimitedAppTile(app, onClick = { onAppClick(app.packageName) }, modifier = Modifier.weight(1f))
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                item(key = "limited_gap") { Spacer(Modifier.height(RcDimens.SectionGap - RcDimens.ItemGap)) }
            }

            if (otherApps.isNotEmpty()) {
                item(key = "other_label") {
                    RcSectionLabel(stringResource(R.string.app_list_all_section))
                    Spacer(Modifier.height(RcDimens.ItemGap))
                }
            }
            items(otherApps, key = { it.packageName }) { app ->
                AppItem(
                    app = app,
                    onClick = { onAppClick(app.packageName) },
                    modifier = Modifier
                        .padding(horizontal = RcDimens.ScreenPadding)
                        .padding(bottom = 10.dp)
                )
            }

            if (filteredApps.isEmpty()) {
                item(key = "empty") {
                    Text(
                        stringResource(R.string.app_list_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 48.dp, start = RcDimens.ScreenPadding, end = RcDimens.ScreenPadding)
                    )
                }
            }
        }
    }
}

@Composable
private fun SortMenuButton(sortOption: SortOption, onSortOptionChanged: (SortOption) -> Unit) {
    var showSortMenu by rememberSaveable { mutableStateOf(false) }
    val c = RcTheme.colors
    Box {
        RcIconButton(
            icon = Icons.AutoMirrored.Rounded.Sort,
            contentDescription = "Sort Options",
            onClick = { showSortMenu = true }
        )
        DropdownMenu(
            expanded = showSortMenu,
            onDismissRequest = { showSortMenu = false },
            shape = RoundedCornerShape(18.dp),
            containerColor = c.background,
            border = BorderStroke(1.dp, c.border),
            shadowElevation = 6.dp,
            tonalElevation = 0.dp
        ) {
            listOf(SortOption.USAGE to "Most used", SortOption.NAME to "Name").forEach { (option, label) ->
                DropdownMenuItem(
                    text = { Text(label, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary) },
                    onClick = {
                        onSortOptionChanged(option)
                        showSortMenu = false
                    },
                    trailingIcon = { RcRadio(selected = sortOption == option, modifier = Modifier.size(20.dp)) }
                )
            }
        }
    }
}

@Composable
private fun AppIcon(app: AppInfo, size: Dp) {
    val bitmap = remember(app.packageName, app.icon) { app.icon?.toBitmap()?.asImageBitmap() }
    if (bitmap != null) {
        Image(bitmap = bitmap, contentDescription = null, modifier = Modifier.size(size))
    }
}

/** Charcoal tile for an app that has a limit: icon, name, usage against the limit. */
@Composable
private fun LimitedAppTile(app: AppInfo, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    val limitMillis = (app.limitMinutes ?: 0L) * 60_000L
    val progress = if (limitMillis > 0) app.usageTimeMillis.toFloat() / limitMillis else 0f
    RcInkCard(onClick = onClick, modifier = modifier.aspectRatio(0.95f), contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            RcIconCircle(size = 44.dp, onInk = true) { AppIcon(app, 26.dp) }
            Spacer(Modifier.weight(1f))
            if (app.isTrackingEnabled) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .background(c.onInk, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = "Tracking enabled",
                        tint = c.ink,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            app.name,
            style = MaterialTheme.typography.titleMedium,
            color = c.onInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            "${formatUsageTime(app.usageTimeMillis)} of ${formatLimit(app.limitMinutes ?: 0L)}",
            style = MaterialTheme.typography.bodySmall,
            color = c.onInkSecondary
        )
        Spacer(Modifier.height(10.dp))
        RcProgressBar(progress = progress, onInk = true)
    }
}

@Composable
fun AppItem(app: AppInfo, onClick: () -> Unit, modifier: Modifier = Modifier) {
    RcListRow(
        modifier = modifier,
        title = app.name,
        subtitle = if (app.usageTimeMillis > 0) formatUsageTime(app.usageTimeMillis) else null,
        leading = { RcIconCircle { AppIcon(app, 26.dp) } },
        onClick = onClick
    )
}

private fun formatUsageTime(millis: Long): String {
    val hours = TimeUnit.MILLISECONDS.toHours(millis)
    val minutes = TimeUnit.MILLISECONDS.toMinutes(millis) % 60
    return if (hours > 0) {
        "${hours}h ${minutes}m"
    } else {
        "${minutes}m"
    }
}

private fun formatLimit(totalMinutes: Long): String {
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        else -> "${m}m"
    }
}

@Preview(showBackground = true)
@Composable
fun AppListScreenPreview() {
    DoomPetTheme {
        AppListScreenContent(
            apps = sampleAppInfo,
            searchQuery = "",
            sortOption = SortOption.USAGE,
            isLoading = false,
            onAppClick = {},
            onSearchQueryChanged = {},
            onSortOptionChanged = {}
        )
    }
}
