package dev.vishnuv.realitycheck.ui.scenes

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.ui.components.rcPressScale
import dev.vishnuv.realitycheck.ui.components.rememberRcPress
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vishnuv.realitycheck.cloud.OurAi
import dev.vishnuv.realitycheck.cloud.REPORT_FAILED
import dev.vishnuv.realitycheck.cloud.ReportReason
import dev.vishnuv.realitycheck.cloud.ReportState
import dev.vishnuv.realitycheck.cloud.sendReport
import dev.vishnuv.realitycheck.ui.components.ProblemLine
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcPrimaryButton
import dev.vishnuv.realitycheck.ui.components.RcTextAction
import dev.vishnuv.realitycheck.ui.components.rcButton
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class ReportViewModel @Inject constructor(private val ourAi: OurAi) : ViewModel() {
    private val _state = MutableStateFlow<ReportState>(ReportState.Choosing())
    val state: StateFlow<ReportState> = _state.asStateFlow()

    fun open() {
        if (_state.value !is ReportState.Sending) _state.value = ReportState.Choosing()
    }

    // The reason last sent, for Try again after a failure
    private var lastReason: ReportReason? = null

    fun send(localId: String, reason: ReportReason) {
        if (_state.value is ReportState.Sending) return
        lastReason = reason
        _state.value = ReportState.Sending(reason)
        viewModelScope.launch { _state.value = sendReport(reason) { ourAi.reportScene(localId, it) } }
    }

    fun retry(localId: String) {
        lastReason?.let { send(localId, it) }
    }
}

// The flag's sheet: one tap on a reason sends it, then a thank-you that offers to delete the scene. onDelete asks
// first, as deleting anywhere else does. While it sends it can't be dismissed, so a failure is always seen.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportSheet(localId: String, onDelete: () -> Unit, onDismiss: () -> Unit, model: ReportViewModel = hiltViewModel()) {
    val c = RcTheme.colors
    val report by model.state.collectAsState()
    val current by rememberUpdatedState(report)
    LaunchedEffect(localId) { model.open() }
    val sheet = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden || current !is ReportState.Sending },
    )
    ModalBottomSheet(
        onDismissRequest = { if (current !is ReportState.Sending) onDismiss() },
        sheetState = sheet,
        containerColor = c.sheet,
        dragHandle = { BottomSheetDefaults.DragHandle(color = c.textTertiary) },
    ) {
        ReportContent(report, onReason = { model.send(localId, it) }, onRetry = { model.retry(localId) }, onDone = onDismiss, onDelete = onDelete)
    }
}

@Composable
private fun ReportContent(report: ReportState, onReason: (ReportReason) -> Unit, onRetry: () -> Unit, onDone: () -> Unit, onDelete: () -> Unit) {
    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = RcDimens.ScreenPadding)
            .padding(bottom = 16.dp),
    ) {
        if (report == ReportState.Sent) Thanks(onDone, onDelete) else Reasons(report, onReason, onRetry)
    }
}

@Composable
private fun Reasons(report: ReportState, onReason: (ReportReason) -> Unit, onRetry: () -> Unit) {
    val c = RcTheme.colors
    val sending = (report as? ReportState.Sending)?.reason
    Text(stringResource(R.string.market_report_report_this_scene), style = MaterialTheme.typography.headlineSmall, color = c.textPrimary)
    Text(
        stringResource(R.string.market_report_what_s_wrong_with_it),
        style = MaterialTheme.typography.bodyMedium,
        color = c.textSecondary,
        modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
    )
    ProblemLine(
        REPORT_FAILED.takeIf { report is ReportState.Choosing && report.failed },
        Modifier.padding(bottom = 8.dp),
        action = stringResource(R.string.problem_try_again),
        onAction = onRetry,
    )
    ReportReason.entries.forEachIndexed { i, reason ->
        if (i > 0) HorizontalDivider(color = c.border)
        val press = rememberRcPress()
        Row(
            Modifier
                .rcPressScale(press)
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .rcButton(reason.label, enabled = sending == null, press = press) { onReason(reason) }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                reason.label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (sending == null || sending == reason) c.textPrimary else c.textTertiary,
                modifier = Modifier.weight(1f),
            )
            if (sending == reason) {
                CircularProgressIndicator(color = c.textPrimary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            } else {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = c.textTertiary, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun Thanks(onDone: () -> Unit, onDelete: () -> Unit) {
    val c = RcTheme.colors
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(c.card), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = c.textPrimary, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.market_report_thanks_we_got_it),
            style = MaterialTheme.typography.headlineSmall,
            color = c.textPrimary,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Text(
            stringResource(R.string.report_we_ll_look_at_this),
            style = MaterialTheme.typography.bodyMedium,
            color = c.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp, bottom = 20.dp),
        )
        RcPrimaryButton(stringResource(R.string.background_done), onDone, Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        RcTextAction(stringResource(R.string.report_delete_this_scene), onDelete, color = c.danger, icon = Icons.Rounded.Delete)
    }
}

@Composable
private fun ReportPreview(report: ReportState, dark: Boolean) {
    DoomPetTheme(darkTheme = dark) {
        Box(Modifier.background(RcTheme.colors.sheet).padding(top = 16.dp)) { ReportContent(report, {}, {}, {}, {}) }
    }
}

@Preview(name = "Reasons, light", widthDp = 360)
@Composable
private fun ReasonsLight() = ReportPreview(ReportState.Choosing(), dark = false)

@Preview(name = "Failed, dark", widthDp = 360)
@Composable
private fun FailedDark() = ReportPreview(ReportState.Choosing(failed = true), dark = true)

@Preview(name = "Sending, light", widthDp = 360)
@Composable
private fun SendingLight() = ReportPreview(ReportState.Sending(ReportReason.HATE), dark = false)

@Preview(name = "Sent, dark", widthDp = 360)
@Composable
private fun SentDark() = ReportPreview(ReportState.Sent, dark = true)
