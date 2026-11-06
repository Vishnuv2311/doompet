package dev.vishnuv.realitycheck.ui.settings

import dev.vishnuv.realitycheck.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vishnuv.realitycheck.cloud.AccountDeleter
import dev.vishnuv.realitycheck.cloud.DELETE_FAILED
import dev.vishnuv.realitycheck.cloud.DeleteState
import dev.vishnuv.realitycheck.cloud.deleteAccountLines
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.onDanger
import dev.vishnuv.realitycheck.ui.components.rcButton
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

// Delete account: the confirm dialog Settings' account group opens, with its progress and failure inside it. The
// deletion itself lives in AccountDeleter, so it carries on if the user leaves Settings.

@HiltViewModel
class DeleteAccountViewModel @Inject constructor(private val deleter: AccountDeleter) : ViewModel() {
    val state: StateFlow<DeleteState> = deleter.state

    // A deletion that ended before this screen opened isn't news here; one still running carries on
    init {
        deleter.reset()
    }

    fun delete() = deleter.start()

    fun reset() = deleter.reset()
}

/** Asks before the account goes. While it is deleting, nothing closes it; the host closes it on [DeleteState.Done]. */
@Composable
fun DeleteAccountDialog(credits: Int?, state: DeleteState, onDelete: () -> Unit, onKeep: () -> Unit) {
    val working = state == DeleteState.Working
    Dialog(
        onDismissRequest = { if (!working) onKeep() },
        properties = DialogProperties(dismissOnBackPress = !working, dismissOnClickOutside = !working),
    ) {
        DeleteAccountCard(credits, state, onDelete, onKeep)
    }
}

@Composable
private fun DeleteAccountCard(credits: Int?, state: DeleteState, onDelete: () -> Unit, onKeep: () -> Unit) {
    val c = RcTheme.colors
    val shape = RoundedCornerShape(28.dp)
    val working = state == DeleteState.Working
    val body = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.sheet)
            .border(BorderStroke(1.dp, c.border), shape)
            .padding(24.dp),
    ) {
        Text(stringResource(R.string.delete_account_delete_your_account), style = MaterialTheme.typography.headlineSmall, color = c.textPrimary)
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.delete_account_this_can_t_be_undone), style = body, color = c.textPrimary)
            deleteAccountLines(credits).forEach { Text(it, style = body, color = c.textSecondary) }
        }
        if (state is DeleteState.Failed) {
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = c.danger, modifier = Modifier.padding(top = 1.dp).size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    state.message,
                    style = body,
                    color = c.textPrimary,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DialogButton(stringResource(R.string.delete_account_keep_account), onKeep, Modifier.weight(1f), enabled = !working, container = c.card, content = c.textPrimary)
            // While deleting it stays red with the progress on it, but takes no taps
            DialogButton(
                if (working) stringResource(R.string.delete_account_deleting) else stringResource(R.string.account_section_delete_account),
                onDelete,
                Modifier.weight(1f),
                enabled = !working,
                container = c.danger,
                content = c.onDanger,
                busy = working,
            )
        }
    }
}

// A 48 dp button of the confirm dialog's shape. busy: shows progress at full colour instead of looking disabled.
@Composable
private fun DialogButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    container: Color,
    content: Color,
    busy: Boolean = false,
) {
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(RcDimens.ButtonRadius))
            .background(if (enabled || busy) container else container.copy(alpha = 0.4f))
            .rcButton(text, enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) {
            CircularProgressIndicator(color = content, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, color = content, maxLines = 2, textAlign = TextAlign.Center)
    }
}

@Composable
private fun PreviewBoth(content: @Composable () -> Unit) {
    Column {
        listOf(false, true).forEach { dark ->
            DoomPetTheme(darkTheme = dark) {
                Box(Modifier.fillMaxWidth().background(RcTheme.colors.background).padding(16.dp)) { content() }
            }
        }
    }
}

@Preview(name = "Delete account, idle", widthDp = 360)
@Composable
private fun DeleteIdlePreview() = PreviewBoth { DeleteAccountCard(9, DeleteState.Idle, {}, {}) }

@Preview(name = "Delete account, deleting", widthDp = 360)
@Composable
private fun DeleteWorkingPreview() = PreviewBoth { DeleteAccountCard(1, DeleteState.Working, {}, {}) }

@Preview(name = "Delete account, failed", widthDp = 360)
@Composable
private fun DeleteFailedPreview() = PreviewBoth { DeleteAccountCard(null, DeleteState.Failed(DELETE_FAILED), {}, {}) }
