package dev.vishnuv.realitycheck.ui.market

import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vishnuv.realitycheck.market.Handles
import dev.vishnuv.realitycheck.market.JoinStep
import dev.vishnuv.realitycheck.market.OLD_RULES_COPY
import dev.vishnuv.realitycheck.market.canAgree
import dev.vishnuv.realitycheck.market.handleHeading
import dev.vishnuv.realitycheck.market.handleHint
import dev.vishnuv.realitycheck.ui.components.RcAccentButton
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.ProblemLine
import dev.vishnuv.realitycheck.ui.components.problemShake
import dev.vishnuv.realitycheck.ui.components.problemField
import dev.vishnuv.realitycheck.ui.update.Updates
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme

// The words a person says to agree to the rules: the one checkbox, as the spec has it
internal val AGREE_LINE: String get() = str(R.string.join_steps_these_are_my_scenes_to)

// The sheet that joins the market: sign in, pick a handle, read the rules and agree. Each step is one screen in the
// sheet; a refusal goes back to the step that can fix it. The caller says what happens once joined.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JoinSheet(
    model: MarketJoinViewModel,
    onJoined: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = RcTheme.colors
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(state.joined) { state.joined?.let(onJoined) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.sheet,
        dragHandle = { BottomSheetDefaults.DragHandle(color = c.textTertiary) },
    ) {
        JoinContent(
            state = state,
            onSignIn = { model.signIn(context) },
            onText = model::setText,
            onContinue = model::continueHandle,
            onAgree = model::setAgreed,
            onJoin = model::join,
            onRetryRules = model::ensureRules,
        )
    }
}

// The current step of a join. Stateless, so the previews can show each step.
@Composable
internal fun JoinContent(
    state: JoinUi,
    onSignIn: () -> Unit,
    onText: (String) -> Unit,
    onContinue: () -> Unit,
    onAgree: (Boolean) -> Unit,
    onJoin: () -> Unit,
    modifier: Modifier = Modifier,
    onRetryRules: () -> Unit = {},
) {
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = RcDimens.ScreenPadding)
            .padding(bottom = 16.dp),
    ) {
        when (state.step) {
            JoinStep.SIGN_IN -> SignInStep(state, onSignIn)
            JoinStep.HANDLE -> HandleStep(state, onText, onContinue)
            JoinStep.RULES -> RulesStep(state, onAgree, onJoin, onRetryRules)
            null -> Unit
        }
    }
}

@Composable
private fun SignInStep(state: JoinUi, onSignIn: () -> Unit) {
    Heading(stringResource(R.string.join_steps_sign_in_to_share), stringResource(R.string.join_steps_sharing_a_scene_needs_a))
    MarketProblem(state.error)
    RcAccentButton(
        stringResource(R.string.join_steps_sign_in_with_google),
        onSignIn,
        Modifier.fillMaxWidth().padding(top = 16.dp),
        busy = state.busy,
    )
}

@Composable
private fun HandleStep(state: JoinUi, onText: (String) -> Unit, onContinue: () -> Unit) {
    val c = RcTheme.colors
    Heading(
        handleHeading(state.hasHandle),
        stringResource(R.string.join_steps_your_handle_shows_on_every),
    )
    MarketField(
        modifier = Modifier.problemShake(state.error),
        wrong = state.error != null,
        label = stringResource(R.string.join_steps_handle),
        value = state.text,
        onChange = onText,
        placeholder = "moth.ball",
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Done,
        ),
    )
    handleHint(state.text)?.let {
        Text(it, style = MaterialTheme.typography.bodySmall, color = c.textSecondary, modifier = Modifier.padding(top = 6.dp))
    }
    MarketProblem(state.error)
    RcAccentButton(
        stringResource(R.string.join_steps_continue),
        onContinue,
        Modifier.fillMaxWidth().padding(top = 16.dp),
        enabled = !state.busy && Handles.normalize(state.text) != null,
    )
}

@Composable
private fun RulesStep(state: JoinUi, onAgree: (Boolean) -> Unit, onJoin: () -> Unit, onRetryRules: () -> Unit) {
    val c = RcTheme.colors
    Heading(stringResource(R.string.join_steps_market_rules), null)
    // The market asks for newer rules than this app has: only an update can show them, so there is nothing to agree to
    if (state.rulesOutdated) {
        val context = LocalContext.current
        ProblemLine(OLD_RULES_COPY, action = stringResource(R.string.problem_update), onAction = { Updates.openStore(context) })
        return
    }
    // Without the text there is nothing to agree to: a retry line stands in, and the button stays off
    if (state.rules.isBlank()) {
        ProblemLine(
            stringResource(R.string.join_steps_couldn_t_load_the_rules),
            action = stringResource(R.string.problem_try_again),
            onAction = onRetryRules,
        )
        MarketProblem(state.error)
        return
    }
    val paragraphs = state.rules.split(Regex("\n\\s*\n")).map { it.trim() }.filter { it.isNotEmpty() }
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 280.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(c.card)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        paragraphs.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary) }
    }
    Spacer(Modifier.size(12.dp))
    AgreeRow(state.agreed, onAgree)
    MarketProblem(state.error)
    RcAccentButton(
        stringResource(R.string.join_steps_agree_and_join),
        onJoin,
        Modifier.fillMaxWidth().padding(top = 12.dp),
        enabled = canAgree(state.rules, state.agreed, state.busy, state.rulesOutdated),
        busy = state.busy,
    )
}

// The one checkbox of the rules: a whole row is the tap target
@Composable
private fun AgreeRow(checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = RcTheme.colors
    val box = RoundedCornerShape(7.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(24.dp)
                .background(if (checked) c.badge else c.card, box)
                .border(1.5.dp, if (checked) c.badge else c.textTertiary, box),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) Icon(Icons.Rounded.Check, contentDescription = null, tint = c.onBadge, modifier = Modifier.size(16.dp))
        }
        Text(AGREE_LINE, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary, modifier = Modifier.weight(1f))
    }
}

// A field in the Night stage's shape: a small label over the text, on a card. The label is its name for a screen reader.
@Composable
internal fun MarketField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    minLines: Int = 1,
    maxLines: Int = 1,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    // What was typed was refused: the field is marked until it changes
    wrong: Boolean = false,
) {
    val c = RcTheme.colors
    val style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium, color = c.textPrimary)
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .problemField(wrong, c.card, RoundedCornerShape(20.dp))
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = c.textSecondary)
        Box(Modifier.padding(top = 4.dp)) {
            if (value.isEmpty() && placeholder != null) Text(placeholder, style = style, color = c.textSecondary)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                textStyle = style,
                cursorBrush = SolidColor(c.textPrimary),
                minLines = minLines,
                maxLines = maxLines,
                keyboardOptions = keyboardOptions,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            )
        }
    }
}

@Composable
private fun Heading(title: String, body: String?) {
    val c = RcTheme.colors
    Text(title, style = MaterialTheme.typography.headlineSmall, color = c.textPrimary)
    if (body != null) Text(body, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
    else Spacer(Modifier.size(12.dp))
}

// ---- Previews ----

private val PREVIEW_RULES = str(R.string.join_steps_the_market_is_where_doompet)

@Composable
private fun PreviewJoin(dark: Boolean, state: JoinUi) {
    DoomPetTheme(darkTheme = dark) {
        Box(Modifier.background(RcTheme.colors.sheet)) {
            JoinContent(state, onSignIn = {}, onText = {}, onContinue = {}, onAgree = {}, onJoin = {})
        }
    }
}

@Preview(name = "Join, sign in, light", widthDp = 360)
@Composable
private fun JoinSignInLight() = PreviewJoin(false, JoinUi(step = JoinStep.SIGN_IN))

@Preview(name = "Join, sign in, dark", widthDp = 360)
@Composable
private fun JoinSignInDark() = PreviewJoin(true, JoinUi(step = JoinStep.SIGN_IN, error = "Couldn't sign in. Try again."))

@Preview(name = "Join, handle, light", widthDp = 360)
@Composable
private fun JoinHandleLight() = PreviewJoin(false, JoinUi(step = JoinStep.HANDLE, text = "moth ball"))

@Preview(name = "Join, handle taken, dark", widthDp = 360)
@Composable
private fun JoinHandleDark() = PreviewJoin(true, JoinUi(step = JoinStep.HANDLE, text = "moth.ball", error = "That handle is taken."))

@Preview(name = "Join, rules, light", widthDp = 360, heightDp = 720)
@Composable
private fun JoinRulesLight() = PreviewJoin(false, JoinUi(step = JoinStep.RULES, text = "moth.ball", rules = PREVIEW_RULES))

@Preview(name = "Join, rules agreed, dark", widthDp = 360, heightDp = 720)
@Composable
private fun JoinRulesDark() = PreviewJoin(true, JoinUi(step = JoinStep.RULES, text = "moth.ball", rules = PREVIEW_RULES, agreed = true))

@Preview(name = "Join, rules too new, light", widthDp = 360)
@Composable
private fun JoinRulesOutdatedLight() = PreviewJoin(false, JoinUi(step = JoinStep.RULES, text = "moth.ball", rules = PREVIEW_RULES, rulesOutdated = true))
