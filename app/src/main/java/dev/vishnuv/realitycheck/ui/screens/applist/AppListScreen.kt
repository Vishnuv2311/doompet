package dev.vishnuv.realitycheck.ui.screens.applist

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.hilt.navigation.compose.hiltViewModel
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.data.model.AppInfo
import dev.vishnuv.realitycheck.ui.theme.RealityCheckTheme
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalMaterial3Api::class)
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

@OptIn(ExperimentalMaterial3Api::class)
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

    var showSortMenu by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(R.string.select_app_title)) },
                actions = {
                    Box {
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(Icons.Rounded.FilterList, contentDescription = "Sort Options")
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Sort by Usage") },
                                onClick = {
                                    onSortOptionChanged(SortOption.USAGE)
                                    showSortMenu = false
                                },
                                leadingIcon = if (sortOption == SortOption.USAGE) {
                                    { Icon(Icons.Rounded.FiberManualRecord, contentDescription = null, modifier = Modifier.size(12.dp)) }
                                } else {
                                    { Spacer(modifier = Modifier.size(12.dp)) }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Sort by Name") },
                                onClick = {
                                    onSortOptionChanged(SortOption.NAME)
                                    showSortMenu = false
                                },
                                leadingIcon = if (sortOption == SortOption.NAME) {
                                    { Icon(Icons.Rounded.FiberManualRecord, contentDescription = null, modifier = Modifier.size(12.dp)) }
                                } else {
                                    { Spacer(modifier = Modifier.size(12.dp)) }
                                }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChanged,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                placeholder = { Text(stringResource(R.string.search_apps_placeholder)) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = MaterialTheme.shapes.extraLarge
            )



            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(filteredApps) { app ->
                        AppItem(app = app, onClick = { onAppClick(app.packageName) })
                    }
                }
            }
        }
    }
}


@Composable
fun AppItem(app: AppInfo, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(app.name, style = MaterialTheme.typography.titleMedium) },
        supportingContent = {
            Column {
                if (app.usageTimeMillis > 0) {
                    Text(
                        text = "Used today: ${formatUsageTime(app.usageTimeMillis)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (app.limitMinutes != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Limit: ${formatLimit(app.limitMinutes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        },
        leadingContent = {
            app.icon?.let { drawable ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    tonalElevation = 2.dp
                ) {
                    Image(
                        bitmap = drawable.toBitmap().asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier
                            .size(48.dp)
                            .padding(4.dp)
                    )
                }
            }
        },
        trailingContent = {
            if (app.isTrackingEnabled) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Tracking enabled",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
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
    RealityCheckTheme {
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
