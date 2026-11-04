package dev.vishnuv.realitycheck.ui.market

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
import dev.vishnuv.realitycheck.market.MarketError
import dev.vishnuv.realitycheck.market.MarketReportReason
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
// The words are the mockup's (MKT.REASONS and the thank-you); the six reasons keep MarketReportReason's order.

@Immutable
sealed interface ReportPhase {
    // Waiting for a tap on one of the reasons
    data object Choosing : ReportPhase

    // That reason is on its way
    data class Sending(val reason: MarketReportReason) : ReportPhase

    // It didn't go; the reasons are there to tap again
    data class Failed(val error: MarketError) : ReportPhase

    // Sent
    data object Thanks : ReportPhase
}

// What a person reads for each reason
fun MarketReportReason.label(): String = when (this) {
    MarketReportReason.SEXUAL -> "Sexual content"
    MarketReportReason.VIOLENT -> "Far too violent or gory"
    MarketReportReason.HATE -> "Hate or bullying"
    MarketReportReason.REAL_PERSON -> "Shows a real person or a child"
    MarketReportReason.COPIED -> "Copied from someone else"
    MarketReportReason.OTHER -> "Something else"
}

// The line under a report that didn't go. Signed out can't happen (reporting needs no account); a refusal reads as
// a failure to try later.
fun reportErrorLine(error: MarketError): String = when (error) {
    MarketError.Offline -> CANT_REACH
    MarketError.Gone -> GONE
    MarketError.Broken, MarketError.SignedOut, MarketError.Refused -> "Couldn't send that. Try again."
}

fun hideLabel(handle: String): String = "Hide scenes by @$handle"

// The sheet around the content. The caller owns whether it is open (onDismiss closes it).
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarketReportSheet(
    phase: ReportPhase,
    handle: String,
    onReason: (MarketReportReason) -> Unit,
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
    onReason: (MarketReportReason) -> Unit,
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
            Text("Thanks, we got it", style = MaterialTheme.typography.headlineSmall, color = c.textPrimary)
            Text(
                "A person will look at this scene.",
                style = MaterialTheme.typography.bodyMedium,
                color = c.textSecondary,
                modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
            )
            RcSecondaryButton("Done", onClick = onDone, modifier = Modifier.fillMaxWidth())
            RcTextAction(
                hideLabel(handle),
                onHide,
                color = c.danger,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
        } else {
            Text("Report this scene", style = MaterialTheme.typography.headlineSmall, color = c.textPrimary)
            Text(
                "What's wrong with it? One tap sends it.",
                style = MaterialTheme.typography.bodyMedium,
                color = c.textSecondary,
                modifier = Modifier.padding(top = 4.dp, bottom = 14.dp),
            )
            if (phase is ReportPhase.Failed) {
                Text(
                    reportErrorLine(phase.error),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = c.danger,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
            }
            val sending = phase as? ReportPhase.Sending
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                MarketReportReason.entries.forEach { reason ->
                    ReasonRow(reason.label(), working = sending?.reason == reason, enabled = sending == null) { onReason(reason) }
                }
            }
        }
    }
}

@Composable
private fun ReasonRow(label: String, working: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val c = RcTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(c.card)
            .rcButton(label, enabled = enabled, onClick = onClick)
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
private fun ReportSendingPreview() = PreviewReport(false, ReportPhase.Sending(MarketReportReason.HATE))

@Preview(name = "Report, failed, dark", widthDp = 411)
@Composable
private fun ReportFailedPreview() = PreviewReport(true, ReportPhase.Failed(MarketError.Offline))

@Preview(name = "Report, thanks, light", widthDp = 411)
@Composable
private fun ReportThanksLightPreview() = PreviewReport(false, ReportPhase.Thanks)

@Preview(name = "Report, thanks, dark", widthDp = 411)
@Composable
private fun ReportThanksDarkPreview() = PreviewReport(true, ReportPhase.Thanks)
