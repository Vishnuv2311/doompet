package dev.vishnuv.realitycheck.ui.screens.config

import android.media.AudioAttributes
import android.media.SoundPool
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.Launch
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.data.model.AppInfo
import dev.vishnuv.realitycheck.data.model.TrackedApp
import dev.vishnuv.realitycheck.ui.components.RcCard
import dev.vishnuv.realitycheck.ui.components.RcDialog
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcIconButton
import dev.vishnuv.realitycheck.ui.components.RcIconCircle
import dev.vishnuv.realitycheck.ui.components.RcInkCard
import dev.vishnuv.realitycheck.ui.components.RcPrimaryButton
import dev.vishnuv.realitycheck.ui.components.RcProgressBar
import dev.vishnuv.realitycheck.ui.components.RcSecondaryButton
import dev.vishnuv.realitycheck.ui.components.RcTopBar
import dev.vishnuv.realitycheck.ui.components.rcContentWidth
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import kotlinx.coroutines.flow.drop
import java.util.concurrent.TimeUnit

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

@Composable
internal fun ConfigScreenContent(
    trackedApp: TrackedApp?,
    appInfo: AppInfo?,
    isExistingTimer: Boolean,
    onBack: () -> Unit,
    onEditOverlay: (String?) -> Unit,
    onUpdateLimit: (Long) -> Unit,
    onRemoveTimer: () -> Unit,
    onSaveConfig: () -> Unit
) {
    var showDurationDialog by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val c = RcTheme.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        RcTopBar(
            title = stringResource(R.string.configure_tracking_title),
            navigation = {
                RcIconButton(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Back", onClick = onBack)
            },
            action = {
                trackedApp?.let {
                    RcIconButton(
                        Icons.AutoMirrored.Rounded.Launch,
                        contentDescription = "Open app",
                        onClick = {
                            context.packageManager.getLaunchIntentForPackage(it.packageName)?.let { intent ->
                                context.startActivity(intent)
                            }
                        }
                    )
                }
            }
        )

        trackedApp?.let { app ->
            val isUsageHigh = appInfo?.let { it.usageTimeMillis > (app.limitMinutes * 60 * 1000) } ?: false

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .rcContentWidth()
                    .padding(horizontal = RcDimens.ScreenPadding)
                    .padding(top = 12.dp, bottom = 16.dp),
            ) {
                AppHeader(appInfo = appInfo, isUsageHigh = isUsageHigh)

                Spacer(Modifier.height(28.dp))

                LimitCard(
                    limitMinutes = app.limitMinutes,
                    usageTimeMillis = appInfo?.usageTimeMillis ?: 0L,
                    onClick = { showDurationDialog = true }
                )

                Spacer(Modifier.height(RcDimens.SectionGap))

                Text(
                    text = "Overlay",
                    style = MaterialTheme.typography.labelMedium,
                    color = c.textSecondary
                )
                Spacer(Modifier.height(RcDimens.ItemGap))

                RcCard(contentPadding = PaddingValues(10.dp)) {
                    if (app.imageUri != null) {
                        AsyncImage(
                            model = app.imageUri,
                            contentDescription = "Overlay Preview",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(300.dp)
                                .clip(RoundedCornerShape(18.dp)),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(c.cardRaised),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .background(c.card, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Image, contentDescription = null, tint = c.textSecondary)
                                }
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    "No overlay yet",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = c.textSecondary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 24.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    RcButtonOnCard(
                        text = "Edit",
                        icon = Icons.Rounded.Edit,
                        onClick = { onEditOverlay(app.imageUri) }
                    )
                }
            }

            // Pinned actions, like the reference's full-width Save at the bottom of "Change photo"
            Row(
                modifier = Modifier
                    .rcContentWidth()
                    .padding(horizontal = RcDimens.ScreenPadding)
                    .padding(top = 8.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isExistingTimer) {
                    RcSecondaryButton(
                        text = "Remove",
                        onClick = onRemoveTimer,
                        icon = Icons.Rounded.Delete,
                        contentColor = c.danger,
                        modifier = Modifier.weight(1f)
                    )
                }
                RcPrimaryButton(
                    text = stringResource(R.string.save_config_button),
                    onClick = onSaveConfig,
                    modifier = Modifier.weight(1f)
                )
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
            CircularProgressIndicator(color = c.ink)
        }
    }
}

/** Centered icon, name and usage, laid out like the avatar block of "My profile". */
@Composable
private fun AppHeader(appInfo: AppInfo?, isUsageHigh: Boolean) {
    val c = RcTheme.colors
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(96.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(c.card),
            contentAlignment = Alignment.Center
        ) {
            val bitmap = remember(appInfo?.icon) { appInfo?.icon?.toBitmap()?.asImageBitmap() }
            if (bitmap != null) {
                Image(bitmap = bitmap, contentDescription = null, modifier = Modifier.size(56.dp))
            } else if (appInfo == null) {
                CircularProgressIndicator(color = c.ink, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
            }
        }
        if (appInfo != null) {
            Spacer(Modifier.height(14.dp))
            Text(
                appInfo.name,
                style = MaterialTheme.typography.headlineSmall,
                color = c.textPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "${formatUsageTime(appInfo.usageTimeMillis)} today",
                style = MaterialTheme.typography.bodyMedium,
                color = if (isUsageHigh) c.danger else c.textSecondary
            )
        }
    }
}

/** Charcoal card holding the daily limit; tapping it opens the duration picker. */
@Composable
private fun LimitCard(limitMinutes: Long, usageTimeMillis: Long, onClick: () -> Unit) {
    val c = RcTheme.colors
    val limitMillis = limitMinutes * 60_000L
    RcInkCard(onClick = onClick, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RcIconCircle(size = 48.dp, onInk = true) {
                Icon(Icons.Rounded.Timer, contentDescription = null, tint = c.onInk, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.daily_limit_title),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.onInkSecondary
                )
                Text(
                    formatDuration(limitMinutes),
                    style = MaterialTheme.typography.headlineMedium,
                    color = c.onInk
                )
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(c.inkRaised)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text("Change", style = MaterialTheme.typography.labelMedium, color = c.onInk)
            }
        }
        Spacer(Modifier.height(18.dp))
        RcProgressBar(
            progress = if (limitMillis > 0) usageTimeMillis.toFloat() / limitMillis else 0f,
            onInk = true
        )
    }
}

/** White button for use on a light-gray card, where the gray secondary button would vanish. */
@Composable
private fun RcButtonOnCard(text: String, icon: ImageVector, onClick: () -> Unit) {
    val c = RcTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.cardRaised)
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = c.textPrimary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = c.textPrimary)
    }
}

@Composable
fun DurationPickerDialog(
    initialMinutes: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    var hours by rememberSaveable { mutableStateOf(initialMinutes / 60) }
    var minutes by rememberSaveable { mutableStateOf(initialMinutes % 60) }

    RcDialog(
        title = "Daily limit",
        onDismissRequest = onDismiss,
        confirmText = "Confirm",
        onConfirm = { onConfirm(hours * 60 + minutes) },
        dismissText = "Cancel"
    ) {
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
                style = MaterialTheme.typography.headlineMedium,
                color = RcTheme.colors.textTertiary,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            WheelPicker(
                items = (0..59).toList(),
                initialIndex = minutes.toInt(),
                onIndexSelected = { minutes = it.toLong() },
                label = "m"
            )
        }
    }
}

/** Tick sound (res/raw/wheel_tick, from tools/sounds/generate_tick.py) plus a clock-tick haptic. */
@Composable
private fun rememberWheelTick(): () -> Unit {
    val context = LocalContext.current
    val view = LocalView.current
    val soundPool = remember {
        SoundPool.Builder()
            .setMaxStreams(2)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .build()
    }
    val soundId = remember(soundPool) { soundPool.load(context, R.raw.wheel_tick, 1) }
    DisposableEffect(soundPool) { onDispose { soundPool.release() } }
    return remember(soundPool, soundId, view) {
        {
            soundPool.play(soundId, 0.6f, 0.6f, 1, 0, 1f)
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }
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
    val tick = rememberWheelTick()

    LaunchedEffect(listState) {
        // Every row passing the centre ticks like a dial; the initial position stays silent
        snapshotFlow { listState.firstVisibleItemIndex }.drop(1).collect { tick() }
    }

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
            color = RcTheme.colors.card,
            shape = RoundedCornerShape(14.dp)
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
                                RcTheme.colors.textPrimary
                            else
                                RcTheme.colors.textTertiary
                        )
                        if (isSelected && label.isNotEmpty()) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(start = 2.dp, bottom = 4.dp),
                                color = RcTheme.colors.textSecondary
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
    DoomPetTheme {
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
