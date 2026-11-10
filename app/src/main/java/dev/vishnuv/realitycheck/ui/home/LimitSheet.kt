package dev.vishnuv.realitycheck.ui.home

import dev.vishnuv.realitycheck.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.rcButton
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlinx.coroutines.launch

// The daily limit: a stepper and four presets. Opened over a dead pet it offers to bring it back: it starts
// past today's count and never goes to or below it, so Save always revives.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LimitSheet(today: Today, onSet: (Int) -> Unit, onDismiss: () -> Unit) {
    val c = RcTheme.colors
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var value by rememberSaveable { mutableIntStateOf(limitSheetStart(today)) }
    var saving by remember { mutableStateOf(false) }
    val floor = limitFloor(today)
    val well = sheetWell(c)
    val name = today.name

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = c.sheet) {
        // Scrolls in landscape and at large fonts, so Save is always reachable
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = RcDimens.ScreenPadding)
                .padding(bottom = 16.dp),
        ) {
            Text(
                if (today.dead) stringResource(R.string.limit_bring_back, name) else stringResource(R.string.limit_how_many_reels_can_take, name),
                style = MaterialTheme.typography.headlineSmall,
                color = c.textPrimary,
            )
            Spacer(Modifier.height(22.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                StepButton(Icons.Rounded.Remove, stringResource(R.string.limit_fewer), well) { value = stepLimit(value, -1, floor) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "$value",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 72.sp,
                            lineHeight = 76.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = c.textPrimary,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    Text(stringResource(R.string.limit_reels_a_day), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                }
                StepButton(Icons.Rounded.Add, stringResource(R.string.limit_more), well) { value = stepLimit(value, +1, floor) }
            }
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LIMIT_PRESETS.forEach { preset ->
                    val on = preset == value
                    // Dead, a preset at or under today's count would leave the pet dead
                    val enabled = presetEnabled(today, preset)
                    Box(
                        Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (on) c.selected else well)
                            .selectable(selected = on, enabled = enabled, role = Role.RadioButton) { value = preset }
                            .then(if (enabled) Modifier else Modifier.semantics { stateDescription = "not available" }),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "$preset",
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            color = when {
                                on -> c.onSelected
                                enabled -> c.textPrimary
                                else -> c.textTertiary
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            val bold = SpanStyle(color = c.textPrimary, fontWeight = FontWeight.Bold)
            Text(
                buildAnnotatedString {
                    if (today.dead) {
                        append(stringResource(R.string.limit_this_raises_your_daily_limit))
                        withStyle(bold) { append(stringResource(R.string.limit_reels, value)) }
                        append(stringResource(R.string.limit_is_back_right_away_and, name, value))
                    } else {
                        append(stringResource(R.string.limit_at))
                        withStyle(bold) { append(stringResource(R.string.limit_reels, value)) }
                        append(stringResource(R.string.limit_is_done_for_the_day, name))
                    }
                },
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                color = c.textSecondary,
            )
            Spacer(Modifier.height(20.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(RcDimens.ButtonHeight)
                    .clip(RoundedCornerShape(RcDimens.ButtonRadius))
                    .background(c.accent)
                    .rcButton(stringResource(R.string.block_editor_save)) {
                        // One save per opening, however fast the taps
                        if (!saving) {
                            saving = true
                            scope.launch { state.hide() }.invokeOnCompletion { onSet(value) }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.block_editor_save), style = MaterialTheme.typography.labelLarge, color = c.onAccent)
            }
        }
    }
}

@Composable
private fun StepButton(icon: ImageVector, description: String, fill: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(fill)
            .rcButton(description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = RcTheme.colors.textPrimary, modifier = Modifier.size(28.dp))
    }
}
