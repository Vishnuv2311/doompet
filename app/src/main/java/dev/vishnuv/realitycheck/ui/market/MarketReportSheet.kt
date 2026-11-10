package dev.vishnuv.realitycheck.ui.market

import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.ui.components.rcPressScale
import dev.vishnuv.realitycheck.ui.components.rememberRcPress
import dev.vishnuv.realitycheck.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vishnuv.realitycheck.cloud.ReportReason
import dev.vishnuv.realitycheck.market.MarketError
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcSecondaryButton
import dev.vishnuv.realitycheck.ui.components.RcTextAction
import dev.vishnuv.realitycheck.ui.components.rcButton
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme

// The market's report sheet. Where the sheet stands:
// - ReportPhase is what it shows; MarketReportContent draws it and knows nothing of the sheet around it, so it can
//   sit in another host or be joined with the Our AI results' report sheet.
// - MarketReportSheet is the bottom sheet that hosts it.
// The thank-you is the mockup's; the six reasons and their words are ReportReason's, shared with the Our AI report.

@Immutable
sealed interface ReportPhase {
    // Waiting for a tap on one of the reasons
    data object Choosing : ReportPhase

    // That reason is on its way
    data class Sending(val reason: ReportReason) : ReportPhase

    // It didn't go; the reasons are there to tap again
    // reason: the one that didn't go, which Try again sends again
    data class Failed(val error: MarketError, val reason: ReportReason? = null) : ReportPhase

    // Sent
    data object Thanks : ReportPhase
}

// The line under a report that didn't go. Signed out can't happen (reporting needs no account); a refusal reads as
// a failure to try later.
fun reportErrorLine(error: MarketError): String = when (error) {
    MarketError.Offline -> CANT_REACH
    MarketError.Gone -> GONE
    MarketError.Broken, MarketError.SignedOut, MarketError.Refused -> str(R.string.market_report_couldn_t_send_that_try)
}

fun hideLabel(handle: String): String = str(R.string.market_report_hide_scenes_by, handle)

// The sheet around the content. The caller owns whether it is open (onDismiss closes it).
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarketReportSheet(
    phase: ReportPhase,
    handle: String,
    onReason: (ReportReason) -> Unit,
    onDone: () -> Unit,
    onHide: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = RcTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.sheet,
        dragHandle = { BottomSheetDefaults.DragHandle(color = c.textTertiary) },
    ) {
        MarketReportContent(phase, handle, onReason, onDone, onHide)
    }
}

@Composable
fun MarketReportContent(
    phase: ReportPhase,
    handle: String,
    onReason: (ReportReason) -> Unit,
    onDone: () -> Unit,
    onHide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = RcTheme.colors
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = RcDimens.ScreenPadding)
            .padding(bottom = 16.dp),
    ) {
        if (phase is ReportPhase.Thanks) {
            Text(stringResource(R.string.market_report_thanks_we_got_it), style = MaterialTheme.typography.headlineSmall, color = c.textPrimary)
            Text(
                stringResource(R.string.market_report_a_person_will_look_at),
                style = MaterialTheme.typography.bodyMedium,
                color = c.textSecondary,
                modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
            )
            RcSecondaryButton(stringResource(R.string.background_done), onClick = onDone, modifier = Modifier.fillMaxWidth())
            RcTextAction(
                hideLabel(handle),
                onHide,
                color = c.danger,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
        } else {
            Text(stringResource(R.string.market_report_report_this_scene), style = MaterialTheme.typography.headlineSmall, color = c.textPrimary)
            Text(
                stringResource(R.string.market_report_what_s_wrong_with_it),
                style = MaterialTheme.typography.bodyMedium,
                color = c.textSecondary,
                modifier = Modifier.padding(top = 4.dp, bottom = 14.dp),
            )
            // Try again sends the same reason; the reasons below can be tapped too
            val failed = phase as? ReportPhase.Failed
            MarketProblem(
                failed?.let { reportErrorLine(it.error) },
                Modifier.padding(bottom = 10.dp),
                onRetry = failed?.reason?.let { reason -> { onReason(reason) } },
            )
            val sending = phase as? ReportPhase.Sending
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                ReportReason.entries.forEach { reason ->
                    ReasonRow(reason.label, working = sending?.reason == reason, enabled = sending == null) { onReason(reason) }
                }
            }
        }
    }
}

@Composable
private fun ReasonRow(label: String, working: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val c = RcTheme.colors
    val press = rememberRcPress()
    Row(
        Modifier
            .rcPressScale(press)
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(c.card)
            .rcButton(label, enabled = enabled, press = press, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = if (enabled || working) c.textPrimary else c.textTertiary,
            modifier = Modifier.weight(1f),
        )
        if (working) {
            CircularProgressIndicator(Modifier.size(18.dp), color = c.textPrimary, trackColor = c.textTertiary, strokeWidth = 2.dp)
        }
    }
}

// ---- Previews ----

@Composable
private fun PreviewReport(dark: Boolean, phase: ReportPhase) {
    DoomPetTheme(darkTheme = dark) {
        Box(Modifier.background(RcTheme.colors.sheet)) {
            MarketReportContent(phase, "maker.3", onReason = {}, onDone = {}, onHide = {})
        }
    }
}

@Preview(name = "Report, light", widthDp = 411)
@Composable
private fun ReportLightPreview() = PreviewReport(false, ReportPhase.Choosing)

@Preview(name = "Report, dark", widthDp = 411)
@Composable
private fun ReportDarkPreview() = PreviewReport(true, ReportPhase.Choosing)

@Preview(name = "Report, sending, light", widthDp = 411)
@Composable
private fun ReportSendingPreview() = PreviewReport(false, ReportPhase.Sending(ReportReason.HATE))

@Preview(name = "Report, failed, dark", widthDp = 411)
@Composable
private fun ReportFailedPreview() = PreviewReport(true, ReportPhase.Failed(MarketError.Offline))

@Preview(name = "Report, thanks, light", widthDp = 411)
@Composable
private fun ReportThanksLightPreview() = PreviewReport(false, ReportPhase.Thanks)

@Preview(name = "Report, thanks, dark", widthDp = 411)
@Composable
private fun ReportThanksDarkPreview() = PreviewReport(true, ReportPhase.Thanks)
