package dev.vishnuv.realitycheck.ui.market

import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vishnuv.realitycheck.market.MAX_IDEA_LENGTH
import dev.vishnuv.realitycheck.market.MAX_NAME_LENGTH
import dev.vishnuv.realitycheck.market.SubmitProblem
import dev.vishnuv.realitycheck.market.submitFieldsOk
import dev.vishnuv.realitycheck.ui.builder.KitStyle
import dev.vishnuv.realitycheck.ui.builder.StylePicker
import dev.vishnuv.realitycheck.ui.builder.look
import dev.vishnuv.realitycheck.ui.components.ProblemLine
import dev.vishnuv.realitycheck.ui.components.RcAccentButton
import dev.vishnuv.realitycheck.ui.components.problemShake
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme

// What a scene sends to the market, as the sheet starts it: the name, the idea and the style, from the scene
@Immutable
data class SubmitDraft(val name: String, val idea: String, val style: KitStyle)

// The sheet that puts a scene in the market. The caller owns whether it is open; onSend gives the fields as typed.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubmitSheet(
    draft: SubmitDraft,
    sending: Boolean,
    error: String?,
    onSend: (name: String, idea: String, style: KitStyle) -> Unit,
    onDismiss: () -> Unit,
    problem: SubmitProblem? = null,
    onReadRules: () -> Unit = {},
    onOk: () -> Unit = onDismiss,
) {
    val c = RcTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.sheet,
        dragHandle = { BottomSheetDefaults.DragHandle(color = c.textTertiary) },
    ) {
        SubmitContent(draft, sending, error, onSend, problem = problem, onReadRules = onReadRules, onOk = onOk)
    }
}

// The fields and the send. The fields start from the draft and are kept until the sheet goes.
@Composable
internal fun SubmitContent(
    draft: SubmitDraft,
    sending: Boolean,
    error: String?,
    onSend: (name: String, idea: String, style: KitStyle) -> Unit,
    modifier: Modifier = Modifier,
    problem: SubmitProblem? = null,
    onReadRules: () -> Unit = {},
    onOk: () -> Unit = {},
) {
    // A line about the name or the idea sits under that field; any other under the fields, by Send
    val nameLine = error.takeIf { problem == SubmitProblem.NAME }
    val ideaLine = error.takeIf { problem == SubmitProblem.IDEA }
    val sendLine = error.takeIf { problem != SubmitProblem.NAME && problem != SubmitProblem.IDEA }
    var name by remember(draft) { mutableStateOf(draft.name.take(MAX_NAME_LENGTH)) }
    var idea by remember(draft) { mutableStateOf(draft.idea.take(MAX_IDEA_LENGTH)) }
    var style by remember(draft) { mutableStateOf(draft.style) }
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = RcDimens.ScreenPadding)
            .padding(bottom = 16.dp),
    ) {
        Text(stringResource(R.string.scene_market_section_put_in_the_market), style = MaterialTheme.typography.headlineSmall, color = RcTheme.colors.textPrimary)
        Text(
            stringResource(R.string.scene_market_section_a_person_checks_every_scene),
            style = MaterialTheme.typography.bodyMedium,
            color = RcTheme.colors.textSecondary,
            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
        )
        MarketField(
            modifier = Modifier.problemShake(nameLine),
            wrong = nameLine != null,
            label = stringResource(R.string.submit_name),
            value = name,
            onChange = { name = it.take(MAX_NAME_LENGTH) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        ProblemLine(nameLine)
        Spacer(Modifier.height(12.dp))
        MarketField(
            modifier = Modifier.problemShake(ideaLine),
            wrong = ideaLine != null,
            label = stringResource(R.string.submit_idea),
            value = idea,
            onChange = { idea = it.take(MAX_IDEA_LENGTH) },
            placeholder = stringResource(R.string.submit_what_happens_people_see_this),
            minLines = 3,
            maxLines = Int.MAX_VALUE,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        ProblemLine(ideaLine)
        Spacer(Modifier.height(16.dp))
        StylePicker(
            chosen = style.look(),
            onPick = { look -> look.style?.let { style = it } },
            withNone = false,
            heading = {
                Text(
                    stringResource(R.string.our_ai_tab_style),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = RcTheme.colors.textSecondary,
                )
            },
        )
        // Read rules opens them; a limit or a scene too big can only be read (OK closes the sheet); anything else can
        // be sent again
        val lineAction: Pair<String?, (() -> Unit)?> = when (problem) {
            SubmitProblem.TERMS -> stringResource(R.string.submit_read_rules) to onReadRules
            SubmitProblem.WAITING, SubmitProblem.TODAY, SubmitProblem.TOO_BIG -> stringResource(R.string.problem_ok) to onOk
            SubmitProblem.OFFLINE, SubmitProblem.OTHER -> stringResource(R.string.problem_try_again) to { onSend(name, idea, style) }
            else -> null to null
        }
        val (action, onAction) = lineAction
        MarketProblem(sendLine, onRetry = onAction?.takeIf { !sending }, action = action)
        RcAccentButton(
            stringResource(R.string.submit_send),
            { onSend(name, idea, style) },
            Modifier.fillMaxWidth().padding(top = 16.dp),
            enabled = !sending && submitFieldsOk(name, idea),
            busy = sending,
        )
    }
}

// ---- Previews ----

private val PREVIEW_DRAFT = SubmitDraft(str(R.string.make_it_mine_moth_vs_lamp), str(R.string.submit_a_moth_keeps_flying_at), KitStyle.CLAY)

@Composable
private fun PreviewSubmit(dark: Boolean, sending: Boolean = false, error: String? = null, problem: SubmitProblem? = null) {
    DoomPetTheme(darkTheme = dark) {
        Box(Modifier.background(RcTheme.colors.sheet)) {
            SubmitContent(PREVIEW_DRAFT, sending, error, onSend = { _, _, _ -> }, problem = problem)
        }
    }
}

@Preview(name = "Submit, light", widthDp = 360, heightDp = 780)
@Composable
private fun SubmitLight() = PreviewSubmit(dark = false)

@Preview(name = "Submit, dark", widthDp = 360, heightDp = 780)
@Composable
private fun SubmitDark() = PreviewSubmit(dark = true)

@Preview(name = "Submit, sending, light", widthDp = 360, heightDp = 780)
@Composable
private fun SubmitSendingLight() = PreviewSubmit(dark = false, sending = true)

@Preview(name = "Submit, refused, dark", widthDp = 360, heightDp = 780)
@Composable
private fun SubmitRefusedDark() = PreviewSubmit(dark = true, error = "That's 10 scenes today. Share more tomorrow.", problem = SubmitProblem.TODAY)

@Preview(name = "Submit, name too long, light", widthDp = 360, heightDp = 780)
@Composable
private fun SubmitNameLight() = PreviewSubmit(dark = false, error = "Keep the name under 40 letters.", problem = SubmitProblem.NAME)
