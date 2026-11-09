package dev.vishnuv.realitycheck.ui.home

import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Close
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.scene.VictimSize
import dev.vishnuv.realitycheck.ui.components.RcAccentButton
import dev.vishnuv.realitycheck.ui.components.RcTextAction
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PetSizeSheet(
    savedSize: Int,
    today: Today,
    prepare: suspend (Int) -> PreparedScene?,
    onSave: suspend (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = RcTheme.colors
    var draft by rememberSaveable { mutableIntStateOf(VictimSize.clamp(savedSize)) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { !saving })
    ModalBottomSheet(onDismissRequest = { if (!saving) onDismiss() }, sheetState = state, containerColor = c.sheet) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.pet_size_title), style = MaterialTheme.typography.titleLarge, color = c.textPrimary, modifier = Modifier.weight(1f))
                IconButton(onClick = { if (!saving) onDismiss() }, enabled = !saving) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.pet_size_cancel), tint = c.textSecondary)
                }
            }
            Text(stringResource(R.string.pet_size_subtitle), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            PetSizeReel(today, prepare, draft)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.pet_size_title), color = c.textPrimary)
                Text(stringResource(R.string.pet_size_percent, draft), color = c.accent, style = MaterialTheme.typography.titleMedium)
            }
            val sliderLabel = stringResource(R.string.pet_size_title)
            // TalkBack would otherwise read the slider's share of its range (25% at 100%), not the size
            val sliderValue = stringResource(R.string.pet_size_percent, draft)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { draft = VictimSize.clamp(draft - VictimSize.STEP) }, enabled = !saving && draft > VictimSize.MIN) {
                    Icon(Icons.Rounded.Remove, stringResource(R.string.pet_size_decrease), tint = c.textPrimary)
                }
                Slider(
                    value = draft.toFloat(), onValueChange = { draft = (it / VictimSize.STEP).roundToInt() * VictimSize.STEP },
                    valueRange = VictimSize.MIN.toFloat()..VictimSize.MAX.toFloat(), steps = (VictimSize.MAX - VictimSize.MIN) / VictimSize.STEP - 1,
                    enabled = !saving,
                    thumb = { Box(Modifier.size(16.dp).background(c.accent, CircleShape)) },
                    track = {
                        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(c.switchTrackOff)) {
                            Box(Modifier.fillMaxWidth((draft - VictimSize.MIN).toFloat() / (VictimSize.MAX - VictimSize.MIN)).fillMaxHeight().background(c.accent))
                        }
                    },
                    modifier = Modifier.weight(1f).semantics { contentDescription = sliderLabel; stateDescription = sliderValue },
                )
                IconButton(onClick = { draft = VictimSize.clamp(draft + VictimSize.STEP) }, enabled = !saving && draft < VictimSize.MAX) {
                    Icon(Icons.Rounded.Add, stringResource(R.string.pet_size_increase), tint = c.textPrimary)
                }
            }
            Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(VictimSize.SMALL to R.string.pet_size_small, VictimSize.DEFAULT to R.string.pet_size_default, VictimSize.LARGE to R.string.pet_size_large).forEach { (size, label) ->
                    val selected = draft == size
                    val shape = RoundedCornerShape(10.dp)
                    Box(
                        Modifier.weight(1f).heightIn(min = 48.dp).clip(shape)
                            .background(if (selected) c.accent.copy(alpha = .1f) else Color.Transparent)
                            .border(1.dp, if (selected) c.accent else c.border, shape)
                            .selectable(selected, enabled = !saving, role = Role.RadioButton) { draft = size }
                            .padding(vertical = 10.dp), contentAlignment = Alignment.Center,
                    ) {
                        Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = if (selected) c.accent else c.textSecondary)
                    }
                }
            }
            Text(stringResource(R.string.pet_size_hint), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
            if (failed) Text(stringResource(R.string.pet_size_failed), color = c.danger, style = MaterialTheme.typography.bodyMedium)
            RcAccentButton(
                stringResource(if (saving) R.string.pet_size_saving else R.string.pet_size_save),
                onClick = {
                    if (!saving) {
                        saving = true
                        failed = false
                        scope.launch {
                            try {
                                onSave(draft)
                                saving = false
                                state.hide()
                                onDismiss()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                saving = false
                                failed = true
                            }
                        }
                    }
                },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth(),
            )
            RcTextAction(stringResource(R.string.pet_size_reset), { draft = VictimSize.DEFAULT }, Modifier.align(Alignment.CenterHorizontally), enabled = !saving)
        }
    }
}
