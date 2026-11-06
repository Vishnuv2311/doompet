package dev.vishnuv.realitycheck.ui.scenes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlinx.coroutines.delay

// After Use this scene: says what happened and offers it back for a few seconds. Sits above the page's bottom button;
// the box around it takes no touches.
@Composable
fun PickUndoBar(undo: PickUndo, name: String, onUndo: () -> Unit, onGone: () -> Unit) {
    val c = RcTheme.colors
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(undo) {
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        delay(SHOWN_MS)
        onGone()
    }
    Box(Modifier.fillMaxSize().navigationBarsPadding().padding(start = RcDimens.ScreenPadding, end = RcDimens.ScreenPadding, bottom = ABOVE_BUTTON_DP.dp), contentAlignment = Alignment.BottomCenter) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(c.ink)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .padding(start = 16.dp, end = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.scene_now_using, name),
                style = MaterialTheme.typography.bodySmall,
                color = c.onInk,
                modifier = Modifier.weight(1f).padding(vertical = 10.dp),
            )
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button, onClick = onUndo)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.scene_undo),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = c.onInk,
                )
            }
        }
    }
}

private const val SHOWN_MS = 5_000L
private const val ABOVE_BUTTON_DP = 92
