package dev.vishnuv.realitycheck.ui.screens.config

import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Launch
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.data.model.AppInfo
import dev.vishnuv.realitycheck.data.model.TrackedApp
import dev.vishnuv.realitycheck.ui.theme.RealityCheckTheme
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfigScreen(
    packageName: String,
    overlayUriResult: String? = null,
    onClearOverlayResult: () -> Unit = {},
    onEditOverlay: (String?) -> Unit = {},
    onBack: () -> Unit,
    viewModel: ConfigViewModel = hiltViewModel()
) {
    val trackedApp by viewModel.trackedApp.collectAsState()
    val appInfo by viewModel.appInfo.collectAsState()
    val saveSuccess by viewModel.saveSuccess.collectAsState()
    val isExistingTimer by viewModel.isExistingTimer.collectAsState()

    LaunchedEffect(packageName) {
        viewModel.loadTrackedApp(packageName)
    }

    LaunchedEffect(overlayUriResult) {
        if (overlayUriResult != null) {
            viewModel.updateImageUri(overlayUriResult)
            viewModel.updateMotivationalText("") // Clear text since it's now in the image
            onClearOverlayResult()
        }
    }

    LaunchedEffect(saveSuccess) {
        if (saveSuccess) {
            onBack()
        }
    }

    ConfigScreenContent(
        trackedApp = trackedApp,
        appInfo = appInfo,
        isExistingTimer = isExistingTimer,
        onBack = onBack,
        onEditOverlay = onEditOverlay,
        onUpdateLimit = viewModel::updateLimit,
        onRemoveTimer = viewModel::removeTimer,
        onSaveConfig = viewModel::saveConfig
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConfigScreenContent(
    trackedApp: TrackedApp?,
    appInfo: AppInfo?,
    isExistingTimer: Boolean,
    onBack: () -> Unit,
    onEditOverlay: (String?) -> Unit,
    onUpdateLimit: (Long) -> Unit,
    onRemoveTimer: () -> Unit,
    onSaveConfig: () -> Unit
) {
    var showDurationDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.configure_tracking_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    trackedApp?.let {
                        IconButton(onClick = {
                            context.packageManager.getLaunchIntentForPackage(it.packageName)?.let { intent ->
                                context.startActivity(intent)
                            }
                        }) {
                            Icon(Icons.AutoMirrored.Rounded.Launch, contentDescription = "Open app")
                        }
                    }
                }
            )
        }
    ) { paddingValues ->
        trackedApp?.let { app ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                val isUsageHigh = appInfo?.let { it.usageTimeMillis > (app.limitMinutes * 60 * 1000) } ?: false

                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ),
                    shape = MaterialTheme.shapes.large
                ) {
                    if (appInfo != null) {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                            headlineContent = { Text(appInfo.name, style = MaterialTheme.typography.titleMedium) },
                            supportingContent = {
                                if (appInfo.usageTimeMillis > 0) {
                                    Text(
                                        text = "Used today: ${formatUsageTime(appInfo.usageTimeMillis)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isUsageHigh) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                    )
                                }
                            },
                            leadingContent = {
                                appInfo.icon?.let { drawable ->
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
                            }
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        }
                    }
                }

                // Duration Selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.daily_limit_label),
                        style = MaterialTheme.typography.titleMedium
                    )

                    OutlinedCard(
                        onClick = { showDurationDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(16.dp)
                                .fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Timer,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = formatDuration(app.limitMinutes),
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 18.sp
                                    )
                                )
                            }
                            Text(
                                text = "Change",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Usage Limit Overlay",
                        style = MaterialTheme.typography.titleMedium
                    )

                    if (app.imageUri != null) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(300.dp),
                            shape = MaterialTheme.shapes.extraLarge,
                            tonalElevation = 4.dp
                        ) {
                            AsyncImage(
                                model = app.imageUri,
                                contentDescription = "Overlay Preview",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        }
                    } else {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp),
                            shape = MaterialTheme.shapes.extraLarge,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("No overlay set. Tap Edit Overlay to create one.", textAlign = TextAlign.Center, modifier = Modifier.padding(16.dp))
                            }
                        }
                    }

                    FilledTonalButton(
                        onClick = { onEditOverlay(app.imageUri) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Edit Overlay")
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                if (isExistingTimer) {
                    OutlinedButton(
                        onClick = onRemoveTimer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        shape = MaterialTheme.shapes.large,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Remove Timer")
                    }
                }

                Button(
                    onClick = onSaveConfig,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = MaterialTheme.shapes.large
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.save_config_button))
                }
            }

            if (showDurationDialog) {
                DurationPickerDialog(
                    initialMinutes = app.limitMinutes,
                    onDismiss = { showDurationDialog = false },
                    onConfirm = { minutes ->
                        onUpdateLimit(minutes)
                        showDurationDialog = false
                    }
                )
            }
        } ?: Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    }
}

@Composable
fun DurationPickerDialog(
    initialMinutes: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    var hours by remember { mutableStateOf(initialMinutes / 60) }
    var minutes by remember { mutableStateOf(initialMinutes % 60) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set Daily Limit") },
        text = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                WheelPicker(
                    items = (0..23).toList(),
                    initialIndex = hours.toInt(),
                    onIndexSelected = { hours = it.toLong() },
                    label = "h"
                )
                Text(
                    text = ":",
                    style = MaterialTheme.typography.displaySmall,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                WheelPicker(
                    items = (0..59).toList(),
                    initialIndex = minutes.toInt(),
                    onIndexSelected = { minutes = it.toLong() },
                    label = "m"
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(hours * 60 + minutes) }) {
                Text("Confirm")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun WheelPicker(
    items: List<Int>,
    initialIndex: Int,
    onIndexSelected: (Int) -> Unit,
    label: String = ""
) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val snapFlingBehavior = rememberSnapFlingBehavior(lazyListState = listState)

    LaunchedEffect(listState.isScrollInProgress) {
        if (!listState.isScrollInProgress) {
            val selectedIndex = listState.firstVisibleItemIndex
            onIndexSelected(items[selectedIndex])
        }
    }

    Box(
        modifier = Modifier
            .width(80.dp)
            .height(120.dp),
        contentAlignment = Alignment.Center
    ) {
        // Selection highlight
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
            shape = MaterialTheme.shapes.small
        ) {}

        LazyColumn(
            state = listState,
            flingBehavior = snapFlingBehavior,
            contentPadding = PaddingValues(vertical = 40.dp),
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            items(items.size) { index ->
                val isSelected = listState.firstVisibleItemIndex == index
                Box(
                    modifier = Modifier
                        .height(40.dp)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = items[index].toString().padStart(2, '0'),
                            style = if (isSelected)
                                MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)
                            else
                                MaterialTheme.typography.bodyLarge,
                            color = if (isSelected)
                                MaterialTheme.colorScheme.primary
                            else
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        )
                        if (isSelected && label.isNotEmpty()) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(start = 2.dp, bottom = 4.dp),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatDuration(totalMinutes: Long): String {
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        else -> "${m}m"
    }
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

@Preview
@Composable
fun ConfigScreenPreview() {
    RealityCheckTheme(dynamicColor = false) {
        ConfigScreenContent(
            trackedApp = TrackedApp(
                packageName = "com.app1",
                limitMinutes = 60,
                motivationalText = "",
                imageUri = null,
                isTrackingEnabled = true
            ),
            appInfo = AppInfo(
                name = "App 1",
                packageName = "com.app1",
                usageTimeMillis = 1000 * 60 * 75, // 75 minutes
                limitMinutes = 60,
                isTrackingEnabled = true
            ),
            isExistingTimer = true,
            onBack = {},
            onEditOverlay = {},
            onUpdateLimit = {},
            onRemoveTimer = {},
            onSaveConfig = {}
        )
    }
}
