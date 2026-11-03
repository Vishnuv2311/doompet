package dev.vishnuv.realitycheck.ui.limits

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.vishnuv.realitycheck.limits.DEFAULT_LIMIT_MIN
import dev.vishnuv.realitycheck.limits.LIMIT_PRESETS_MIN
import dev.vishnuv.realitycheck.limits.stepMinutes
import dev.vishnuv.realitycheck.ui.components.RcAccentButton
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcTextAction
import dev.vishnuv.realitycheck.ui.components.rcButton
import dev.vishnuv.realitycheck.ui.home.sheetWell
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlinx.coroutines.launch

// One app's daily limit: a stepper and four presets, laid out like the home's reel limit. Opened with no
// limit it starts at the default; with one, at the saved value. Save closes the sheet first, then calls
// [onSave] once, however fast the taps.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppLimitSheet(
    app: String,
    icon: ImageBitmap?,
    current: Int?,
    usedMs: Long?,
    onSave: (Int) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = RcTheme.colors
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var value by rememberSaveable(app) { mutableIntStateOf(current ?: DEFAULT_LIMIT_MIN) }
    var finished by remember { mutableStateOf(false) }
    val well = sheetWell(c)

    // Save and Remove share one guard, so the sheet answers once per opening
    fun finish(then: () -> Unit) {
        if (finished) return
        finished = true
        scope.launch { state.hide() }.invokeOnCompletion { then() }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = c.sheet) {
        // Scrolls in landscape and at large fonts, so Save is always reachable
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = RcDimens.ScreenPadding)
                .padding(bottom = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(well), contentAlignment = Alignment.Center) {
                    AppIconContent(icon, app, iconSize = 28.dp)
                }
                Spacer(Modifier.width(14.dp))
                Text(
                    "How long a day on $app?",
                    style = MaterialTheme.typography.headlineSmall,
                    color = c.textPrimary,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(22.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                StepButton(Icons.Rounded.Remove, "Shorter", well) { value = stepMinutes(value, -1) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    val text = formatMinutes(value)
                    // Sized in dp, not sp: a big font setting would push "1h 15m" past the room between the
                    // buttons and clip it. The longer the text, the smaller it is.
                    val size = when {
                        text.length <= 4 -> 72.dp
                        text.length <= 6 -> 44.dp
                        else -> 38.dp
                    }
                    Box(Modifier.height(80.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text,
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontSize = with(LocalDensity.current) { size.toSp() },
                                lineHeight = with(LocalDensity.current) { (size + 4.dp).toSp() },
                                fontWeight = FontWeight.ExtraBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = c.textPrimary,
                            maxLines = 1,
                            softWrap = false,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                    Text("a day", style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                }
                StepButton(Icons.Rounded.Add, "Longer", well) { value = stepMinutes(value, +1) }
            }
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LIMIT_PRESETS_MIN.forEach { preset ->
                    val on = preset == value
                    Box(
                        Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (on) c.ink else well)
                            .selectable(selected = on, role = Role.RadioButton) { value = preset },
                        contentAlignment = Alignment.Center,
                    ) {
                        // Grey on the dark well is under 4.5:1, so the unchosen presets are full-strength text
                        Text(
                            formatMinutes(preset),
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            color = if (on) c.onInk else c.textPrimary,
                            maxLines = 1,
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                limitHelper(app, value, usedMs),
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                color = c.textSecondary,
            )
            Spacer(Modifier.height(20.dp))
            RcAccentButton("Save", onClick = { finish { onSave(value) } }, modifier = Modifier.fillMaxWidth())
            if (current != null) {
                Spacer(Modifier.height(4.dp))
                RcTextAction("Remove limit", onClick = { finish(onRemove) }, modifier = Modifier.fillMaxWidth(), color = c.danger)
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
