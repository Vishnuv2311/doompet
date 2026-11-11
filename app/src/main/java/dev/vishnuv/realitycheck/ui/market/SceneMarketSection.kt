package dev.vishnuv.realitycheck.ui.market

import dev.vishnuv.realitycheck.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vishnuv.realitycheck.market.JoinStart
import dev.vishnuv.realitycheck.market.canSend
import dev.vishnuv.realitycheck.market.OFFLINE_COPY
import dev.vishnuv.realitycheck.market.SubmitProblem
import dev.vishnuv.realitycheck.market.refusalNoteText
import dev.vishnuv.realitycheck.market.refusalSaysResend
import dev.vishnuv.realitycheck.market.showTakeOut
import dev.vishnuv.realitycheck.market.submitStatusText
import dev.vishnuv.realitycheck.ui.components.RcAccentButton
import dev.vishnuv.realitycheck.ui.components.RcCard
import dev.vishnuv.realitycheck.ui.components.RcConfirmDialog
import dev.vishnuv.realitycheck.ui.components.RcSecondaryButton
import dev.vishnuv.realitycheck.ui.components.RcTextAction
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// Which sheet of the scene's market part is open
private enum class MarketSheet { JOIN, SUBMIT, TAKE_OUT }

// The scene page's market part: Put in the market (Send a new version when it is listed), where its submission
// stands, and Take it out of the market. Nothing shows for a scene that came from the market.
@Composable
fun SceneMarketSection(
    localId: String,
    model: SceneMarketViewModel = hiltViewModel(key = "market-scene:$localId"),
    join: MarketJoinViewModel = hiltViewModel(key = "market-join:scene"),
) {
    LaunchedEffect(localId) { model.bind(localId) }
    val state by model.state.collectAsStateWithLifecycle()
    val status by model.status.collectAsStateWithLifecycle()
    val liveListing by model.liveListing.collectAsStateWithLifecycle()
    val statusLoaded by model.statusLoaded.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var sheet by remember { mutableStateOf<MarketSheet?>(null) }
    var draft by remember { mutableStateOf<SubmitDraft?>(null) }
    // The submit sheet opens clean: an earlier failure isn't shown on it again
    LaunchedEffect(sheet) { if (sheet == MarketSheet.SUBMIT) model.clearError() }
    if (state.canSubmit != true) return

    val current = status?.status
    // Put in the market: the join first when it has something to ask (sign-in, handle, rules), then the sheet
    val put: () -> Unit = {
        scope.launch {
            try {
                draft = model.draft()
                when (join.begin(changing = false)) {
                    JoinStart.ASK -> sheet = MarketSheet.JOIN
                    JoinStart.READY -> sheet = MarketSheet.SUBMIT
                    // The sheet stays shut and the card says why
                    JoinStart.FAILED -> model.showOffline()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                model.showError(e)
            }
        }
    }
    // The pet's question, the chip and the Share sheet ask for the same as the button below
    val currentPut by rememberUpdatedState(put)
    LaunchedEffect(model) { model.putRequests.collect { currentPut() } }
    Spacer(Modifier.height(12.dp))
    SceneMarketContent(
        line = submitStatusText(status),
        note = refusalNoteText(status),
        refused = current == "refused",
        // Taking out and "a new version" follow the scene's live listing, not the latest submission
        live = showTakeOut(liveListing),
        // Nothing is sent before the status is read, or while the last one is still being checked or reviewed
        canSend = canSend(statusLoaded, current, state.sending),
        busy = state.sending || state.withdrawing,
        // The sheet shows its own failure; the card shows the others
        error = if (sheet == null) state.error else null,
        onPut = put,
        onTakeOut = { sheet = MarketSheet.TAKE_OUT },
        sendAgain = refusalSaysResend(status),
        // Try again does what failed; a submit's other lines (a limit, a scene too big) have none
        onRetry = when (state.retry) {
            MarketRetry.PUT -> put
            MarketRetry.TAKE_OUT -> model::withdraw
            null -> if (state.problem == SubmitProblem.TERMS) put else null
        },
        retryLabel = if (state.retry == null && state.problem == SubmitProblem.TERMS) stringResource(R.string.submit_read_rules) else null,
    )
    when (sheet) {
        MarketSheet.JOIN -> JoinSheet(join, onJoined = { sheet = MarketSheet.SUBMIT }, onDismiss = { sheet = null })
        MarketSheet.SUBMIT -> draft?.let { d ->
            SubmitSheet(
                draft = d,
                sending = state.sending,
                error = state.error,
                onSend = { name, idea, style -> model.submit(name, idea, style) { sheet = null } },
                onDismiss = { sheet = null },
                problem = state.problem,
                // The rules changed since the join: the join sheet shows them, then this sheet comes back
                onReadRules = {
                    sheet = null
                    put()
                },
                // A limit or a scene too big, read: the line goes with the sheet
                onOk = {
                    sheet = null
                    model.clearError()
                },
            )
        }
        MarketSheet.TAKE_OUT -> RcConfirmDialog(
            title = stringResource(R.string.scene_market_section_take_it_out_of_the),
            text = stringResource(R.string.scene_market_section_people_won_t_find_it),
            keepText = stringResource(R.string.builder_keep_it),
            goText = stringResource(R.string.scene_market_section_take_it_out),
            onKeep = { sheet = null },
            onGo = {
                sheet = null
                model.withdraw()
            },
            danger = true,
        )
        null -> Unit
    }
}

// The card without its model. line: the status ("In the market", "Checking"...), or null for none yet. note: the
// line under a refusal (refusalNoteText), or null.
@Composable
internal fun SceneMarketContent(
    line: String?,
    refused: Boolean,
    live: Boolean,
    canSend: Boolean,
    busy: Boolean,
    error: String?,
    onPut: () -> Unit,
    onTakeOut: () -> Unit,
    modifier: Modifier = Modifier,
    note: String? = null,
    sendAgain: Boolean = false,
    onRetry: (() -> Unit)? = null,
    retryLabel: String? = null,
) {
    val c = RcTheme.colors
    RcCard(modifier.fillMaxWidth()) {
        Text(stringResource(R.string.market_stage_market), style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
        if (line != null) {
            Text(
                line,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (refused) c.danger else c.textPrimary,
                modifier = Modifier.padding(top = 4.dp),
            )
            if (note != null) {
                Text(note, style = MaterialTheme.typography.bodySmall, color = c.textSecondary, modifier = Modifier.padding(top = 2.dp))
            }
        } else {
            Text(
                stringResource(R.string.scene_market_section_a_person_checks_every_scene),
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        MarketProblem(error, onRetry = onRetry?.takeIf { !busy }, action = retryLabel)
        if (canSend) {
            Spacer(Modifier.height(12.dp))
            when {
                // The note says the scene didn't arrive or wasn't checked: sending it again is the fix
                sendAgain -> RcAccentButton(stringResource(R.string.submit_send_again), onPut, Modifier.fillMaxWidth(), enabled = !busy)
                live -> RcSecondaryButton(stringResource(R.string.scene_market_section_send_a_new_version), onPut, Modifier.fillMaxWidth(), enabled = !busy)
                else -> RcAccentButton(stringResource(R.string.scene_market_section_put_in_the_market), onPut, Modifier.fillMaxWidth(), enabled = !busy)
            }
        }
        if (live) {
            RcTextAction(stringResource(R.string.scene_market_section_take_it_out_of_the_2), onTakeOut, Modifier.fillMaxWidth(), enabled = !busy)
        }
    }
}

// ---- Previews ----

@Composable
private fun PreviewMarket(dark: Boolean, line: String?, refused: Boolean = false, live: Boolean = false, canSend: Boolean = true, error: String? = null, note: String? = null) {
    DoomPetTheme(darkTheme = dark) {
        SceneMarketContent(line, refused, live, canSend, busy = false, error = error, onPut = {}, onTakeOut = {}, modifier = Modifier.padding(16.dp), note = note)
    }
}

@Preview(name = "Market, not sent, light", widthDp = 360)
@Composable
private fun MarketNotSentLight() = PreviewMarket(dark = false, line = null)

@Preview(name = "Market, not sent, dark", widthDp = 360)
@Composable
private fun MarketNotSentDark() = PreviewMarket(dark = true, line = null, error = OFFLINE_COPY)

@Preview(name = "Market, checking, light", widthDp = 360)
@Composable
private fun MarketCheckingLight() = PreviewMarket(dark = false, line = "Checking", canSend = false)

@Preview(name = "Market, in the market, dark", widthDp = 360)
@Composable
private fun MarketLiveDark() = PreviewMarket(dark = true, line = "In the market", live = true)

@Preview(name = "Market, refused, light", widthDp = 360)
@Composable
private fun MarketRefusedLight() = PreviewMarket(dark = false, line = "Not accepted: it copies someone else's scene.", refused = true)

@Preview(name = "Market, refused with a note, dark", widthDp = 360)
@Composable
private fun MarketRefusedNoteDark() = PreviewMarket(dark = true, line = "Not accepted: something else.", refused = true, note = "The cat's face is cut off in the last stage.")
