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
import dev.vishnuv.realitycheck.market.submitFieldsOk
import dev.vishnuv.realitycheck.ui.builder.KitStyle
import dev.vishnuv.realitycheck.ui.builder.StyleTiles
import dev.vishnuv.realitycheck.ui.components.RcAccentButton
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
) {
    val c = RcTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.sheet,
        dragHandle = { BottomSheetDefaults.DragHandle(color = c.textTertiary) },
    ) {
        SubmitContent(draft, sending, error, onSend)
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
) {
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
            label = "Name",
            value = name,
            onChange = { name = it.take(MAX_NAME_LENGTH) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        Spacer(Modifier.height(12.dp))
        MarketField(
            label = "What's the idea?",
            value = idea,
            onChange = { idea = it.take(MAX_IDEA_LENGTH) },
            placeholder = stringResource(R.string.submit_what_happens_people_see_this),
            minLines = 3,
            maxLines = Int.MAX_VALUE,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.our_ai_tab_style),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = RcTheme.colors.textSecondary,
        )
        StyleTiles(selected = style, onSelect = { style = it }, modifier = Modifier.padding(top = 8.dp))
        ErrorLine(error)
        RcAccentButton(
            if (sending) stringResource(R.string.submit_sending) else stringResource(R.string.submit_send),
            { onSend(name, idea, style) },
            Modifier.fillMaxWidth().padding(top = 16.dp),
            enabled = !sending && submitFieldsOk(name, idea),
        )
    }
}

// ---- Previews ----

private val PREVIEW_DRAFT = SubmitDraft(str(R.string.make_it_mine_moth_vs_lamp), str(R.string.submit_a_moth_keeps_flying_at), KitStyle.CLAY)

@Composable
private fun PreviewSubmit(dark: Boolean, sending: Boolean = false, error: String? = null) {
    DoomPetTheme(darkTheme = dark) {
        Box(Modifier.background(RcTheme.colors.sheet)) {
            SubmitContent(PREVIEW_DRAFT, sending, error, onSend = { _, _, _ -> })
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
private fun SubmitRefusedDark() = PreviewSubmit(dark = true, error = "Too many scenes today")
