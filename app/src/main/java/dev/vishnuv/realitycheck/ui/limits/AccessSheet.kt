package dev.vishnuv.realitycheck.ui.limits

import dev.vishnuv.realitycheck.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.vishnuv.realitycheck.limits.Access
import dev.vishnuv.realitycheck.ui.components.RcAccentButton
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcTextAction
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlinx.coroutines.launch

// The only place App Limits asks for a permission: right after the user saves a limit, for the first thing
// it still lacks. [onGo] opens the system screen (Usage access) or plan 2's disclosure (Accessibility); "Not
// now" keeps the limit, and the Limits screen's banner says why it is paused.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccessSheet(access: Access, app: String, onGo: () -> Unit, onDismiss: () -> Unit) {
    val c = RcTheme.colors
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    // One answer per opening, however fast the taps
    var answered by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = c.sheet) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = RcDimens.ScreenPadding)
                .padding(bottom = 16.dp),
        ) {
            when (access) {
                Access.USAGE -> {
                    Text(stringResource(R.string.access_to_time_doompet_needs_usage, app), style = MaterialTheme.typography.headlineSmall, color = c.textPrimary)
                    Spacer(Modifier.height(18.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        AccessLine(Icons.Rounded.Schedule, stringResource(R.string.access_it_sees_how_long_each))
                        AccessLine(Icons.Rounded.VisibilityOff, stringResource(R.string.access_it_never_sees_what_you))
                        AccessLine(Icons.Rounded.PhoneAndroid, stringResource(R.string.access_times_stay_on_this_phone))
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.access_next_find_doompet_in_the), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                }
                Access.ACCESSIBILITY -> {
                    Text(stringResource(R.string.access_to_close_on_time_doompet, app), style = MaterialTheme.typography.headlineSmall, color = c.textPrimary)
                }
            }
            Spacer(Modifier.height(20.dp))
            RcAccentButton(
                if (access == Access.USAGE) stringResource(R.string.access_open_settings) else stringResource(R.string.access_turn_on),
                onClick = {
                    if (!answered) {
                        answered = true
                        onGo()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            RcTextAction(
                stringResource(R.string.keep_card_no),
                onClick = {
                    if (!answered) {
                        answered = true
                        scope.launch { state.hide() }.invokeOnCompletion { onDismiss() }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun AccessLine(icon: ImageVector, text: String) {
    val c = RcTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = c.textPrimary, modifier = Modifier.size(20.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary, modifier = Modifier.weight(1f))
    }
}
