package dev.vishnuv.realitycheck.ui.builder

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.pack.Cell
import dev.vishnuv.realitycheck.pack.SceneSize
import dev.vishnuv.realitycheck.ui.components.FrameTile
import dev.vishnuv.realitycheck.ui.components.LocalProblemPill
import dev.vishnuv.realitycheck.ui.components.ProblemIcon
import dev.vishnuv.realitycheck.ui.components.ProblemLine
import dev.vishnuv.realitycheck.ui.components.problemShake
import dev.vishnuv.realitycheck.ui.components.RcAccentButton
import dev.vishnuv.realitycheck.ui.components.RcChoiceChip
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcSecondaryButton
import dev.vishnuv.realitycheck.ui.components.RcTextAction
import dev.vishnuv.realitycheck.ui.components.tile
import dev.vishnuv.realitycheck.ui.components.tileLine
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme

// A scene made with the user's own AI, in three pages: say what gets hit and send it to your AI; add what it made
// (a picture of 9, separate pictures or a zip, worked out here); check the frames and save. No JSON passes by the user.
@Composable
fun YourAiTab(onDone: (String?) -> Unit, onImport: () -> Unit, onSceneKit: () -> Unit, model: YourAiViewModel = hiltViewModel()) {
    val state by model.state.collectAsState()
    val context = LocalContext.current
    val pill = LocalProblemPill.current
    var previewing by remember { mutableStateOf(false) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PICK)) { uris ->
        if (uris.isNotEmpty()) model.addImages(uris)
    }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) model.addImages(uris)
    }
    BackHandler(enabled = state.page != YourAiPage.DESCRIBE) { model.back() }
    val nothingToPaste = stringResource(R.string.toast_no_clipboard_image)
    val send = {
        sendToAi(context, model.message())
        model.sent()
    }

    when (state.page) {
        YourAiPage.DESCRIBE -> DescribePage(
            state,
            DescribeActions(model::setDescription, model::setLook, model::setSize, model::setDelivery, send, onImport, onSceneKit),
        )
        YourAiPage.ADD -> AddPage(
            state,
            AddActions(
                gallery = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                files = { files.launch(ADD_TYPES) },
                paste = {
                    val uri = clipboardImage(context)
                    if (uri == null) pill.show(nothingToPaste)
                    else model.addImages(listOf(uri))
                },
                removeAll = model::removeAll,
                toCheck = model::toCheck,
                sendAgain = send,
                removePicture = model::removePicture,
                dismissError = model::dismissError,
            ),
        )
        YourAiPage.CHECK -> CheckPage(
            state,
            CheckActions(
                tap = model::tapFrame,
                play = { previewing = true },
                save = { model.save { onDone(it) } },
                startAgain = { model.removeAll(); model.toAdd() },
                onProblem = { a ->
                    when (a) {
                        ProblemAction.ADD_MORE -> model.back()
                        ProblemAction.REMOVE_ALL -> { model.removeAll(); model.toAdd() }
                        ProblemAction.START_OVER -> model.startOver()
                        ProblemAction.TRY_AGAIN -> model.save { onDone(it) }
                        else -> model.dismissError()
                    }
                },
            ),
        )
    }
    if (previewing) ScenePreviewDialog(prepare = model::preview, onDismiss = { previewing = false })
}

// The message goes to whichever app the user picks, and to the clipboard too, since some apps open with an empty box
private fun sendToAi(context: Context, text: String) {
    copyPrompt(context, text)
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    try {
        context.startActivity(Intent.createChooser(send, context.getString(R.string.your_ai_send_title)))
        Toast.makeText(context, R.string.your_ai_sent_toast, Toast.LENGTH_LONG).show()
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.your_ai_no_share_app, Toast.LENGTH_LONG).show()
    }
}

private class DescribeActions(
    val setDescription: (String) -> Unit,
    val setLook: (YourAiLook) -> Unit,
    val setSize: (SceneSize) -> Unit,
    val setDelivery: (Delivery) -> Unit,
    val send: () -> Unit,
    val import: () -> Unit,
    val sceneKit: () -> Unit,
)

private class AddActions(
    val gallery: () -> Unit,
    val files: () -> Unit,
    val paste: () -> Unit,
    val removeAll: () -> Unit,
    val toCheck: () -> Unit,
    val sendAgain: () -> Unit,
    val removePicture: (Int) -> Unit = {},
    val dismissError: () -> Unit = {},
)

private class CheckActions(
    val tap: (Int) -> Unit,
    val play: () -> Unit,
    val save: () -> Unit,
    val startAgain: () -> Unit,
    val onProblem: (ProblemAction) -> Unit = {},
)

@Composable
private fun DescribePage(state: YourAiState, actions: DescribeActions) {
    val c = RcTheme.colors
    var allLooks by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // The other way: the whole scene made on a computer. On top, so it's seen first.
        KitCard(actions.sceneKit)
        PageHead(1, stringResource(R.string.your_ai_what_gets_hit))
        StepField(
            label = stringResource(R.string.your_ai_words_label),
            value = state.description,
            onChange = actions.setDescription,
            placeholder = stringResource(R.string.scene_kit_my_red_car_people_throw),
            minLines = 2,
        )
        if (wordsTooShort(state.description)) MoreWordsLine()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { FieldLabel(stringResource(R.string.your_ai_style)) }
            RcTextAction(stringResource(R.string.your_ai_see_all, YourAiLook.entries.size), { allLooks = true })
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            lookRow(state.look).forEach { look -> LookTile(look, look == state.look, { actions.setLook(look) }, Modifier.width(76.dp)) }
        }
        FieldLabel(stringResource(R.string.your_ai_movement))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RcChoiceChip(stringResource(R.string.your_ai_normal), state.size == SceneSize.NORMAL, { actions.setSize(SceneSize.NORMAL) }, Modifier.weight(1f))
            RcChoiceChip(stringResource(R.string.your_ai_more), state.size == SceneSize.MORE, { actions.setSize(SceneSize.MORE) }, Modifier.weight(1f))
        }
        FieldLabel(stringResource(R.string.your_ai_gives_back))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RcChoiceChip(stringResource(R.string.your_ai_one_picture), state.delivery == Delivery.SHEET, { actions.setDelivery(Delivery.SHEET) }, Modifier.weight(1f))
            RcChoiceChip(stringResource(R.string.your_ai_a_zip), state.delivery == Delivery.ZIP, { actions.setDelivery(Delivery.ZIP) }, Modifier.weight(1f))
        }
        Note(stringResource(if (state.delivery == Delivery.SHEET) R.string.your_ai_one_picture_note else R.string.your_ai_a_zip_note))
        Spacer(Modifier.size(4.dp))
        RcAccentButton(stringResource(R.string.your_ai_send), actions.send, Modifier.fillMaxWidth(), enabled = state.canSend)
        Text(
            stringResource(R.string.your_ai_tab_free_your_ai_draws_the),
            style = MaterialTheme.typography.bodySmall,
            color = c.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        RcTextAction(stringResource(R.string.your_ai_tab_or_import_a_doompet_file), actions.import)
    }
    if (allLooks) AllLooksSheet(state.look, onPick = { actions.setLook(it); allLooks = false }, onDismiss = { allLooks = false })
}

@Composable
private fun AddPage(state: YourAiState, actions: AddActions) {
    val c = RcTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PageHead(2, stringResource(R.string.your_ai_add_title))
        Note(stringResource(R.string.your_ai_add_body))
        if (state.images.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.your_ai_added, state.images.size),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                    color = c.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                RcTextAction(stringResource(R.string.your_ai_remove_all), actions.removeAll)
            }
            // A wrong count shakes the pictures, once each time it changes
            val shake = if (state.problem?.wrongCount == true) state.images.size else null
            Row(Modifier.problemShake(shake).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                state.images.forEachIndexed { i, file ->
                    FrameTile(state.thumbs[file], stringResource(R.string.your_ai_frame, i + 1, ""), Modifier.size(64.dp), number = i + 1)
                }
            }
        }
        when {
            state.cutting -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = c.textPrimary)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.your_ai_cutting), style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
            }
            else -> {
                val problem = state.problem
                ProblemLine(
                    problem?.text,
                    head = problem?.head,
                    action = problem?.action?.label(),
                    onAction = problem?.let { p ->
                        {
                            val picture = p.picture
                            if (p.action == ProblemAction.REMOVE && picture != null) actions.removePicture(picture) else actions.removeAll()
                        }
                    },
                    icon = if (problem?.picture != null) ProblemIcon.PICTURE else ProblemIcon.ALERT,
                )
            }
        }
        // Nothing that came would open: Add again opens the gallery
        val error = state.error
        ProblemLine(
            error?.text,
            action = error?.action?.label(),
            onAction = error?.action?.let { a -> if (a == ProblemAction.ADD_AGAIN) actions.gallery else actions.dismissError },
            icon = ProblemIcon.PICTURE,
        )
        Spacer(Modifier.size(4.dp))
        if (state.frames.isNotEmpty() && !state.cutting) {
            RcAccentButton(stringResource(R.string.your_ai_see_frames), actions.toCheck, Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RcSecondaryButton(stringResource(R.string.your_ai_tab_from_gallery), actions.gallery, Modifier.weight(1f))
                RcSecondaryButton(stringResource(R.string.your_ai_files_or_zip), actions.files, Modifier.weight(1f))
            }
        } else {
            RcAccentButton(stringResource(R.string.your_ai_tab_from_gallery), actions.gallery, Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RcSecondaryButton(stringResource(R.string.your_ai_files_or_zip), actions.files, Modifier.weight(3f))
                RcSecondaryButton(stringResource(R.string.your_ai_tab_paste), actions.paste, Modifier.weight(2f))
            }
        }
        RcTextAction(stringResource(R.string.your_ai_send_again), actions.sendAgain)
    }
}

@Composable
private fun CheckPage(state: YourAiState, actions: CheckActions) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PageHead(3, stringResource(R.string.your_ai_check_title))
        Note(stringResource(R.string.your_ai_check_body))
        if (state.custom) Note(stringResource(R.string.your_ai_custom_note))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            state.frames.withIndex().chunked(CHECK_COLUMNS).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (i, frame) ->
                        val role = if (state.custom) "" else roleLabel(roleOf(i))
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            FrameTile(
                                image = frame.thumb,
                                description = stringResource(R.string.your_ai_frame, i + 1, role),
                                number = i + 1,
                                selected = frame.id == state.selected,
                                onClick = { actions.tap(frame.id) },
                            )
                            if (role.isNotEmpty()) {
                                Text(
                                    role,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = RcTheme.colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                        }
                    }
                    repeat(CHECK_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        Spacer(Modifier.size(4.dp))
        RcSecondaryButton(stringResource(R.string.your_ai_play), actions.play, Modifier.fillMaxWidth(), enabled = state.canSave)
        if (state.saving) SavingButton()
        else RcAccentButton(stringResource(R.string.your_ai_tab_save_to_my_scenes), actions.save, Modifier.fillMaxWidth(), enabled = state.canSave)
        val error = state.error
        ProblemLine(error?.text, action = error?.action?.label(), onAction = error?.action?.let { a -> { actions.onProblem(a) } })
        RcTextAction(stringResource(R.string.your_ai_remove_all), actions.startAgain)
    }
}

@Composable
private fun roleLabel(cell: Cell): String = stringResource(
    when (cell) {
        Cell.CALM -> R.string.your_ai_role_calm
        Cell.HIT_0, Cell.HIT_1, Cell.HIT_2 -> R.string.your_ai_role_hit
        Cell.DENTED -> R.string.your_ai_role_dented
        Cell.BROKEN -> R.string.your_ai_role_broken
        Cell.WRECKED -> R.string.your_ai_role_wrecked
        Cell.END -> R.string.your_ai_role_end
        Cell.THROWN -> R.string.your_ai_role_thrown
    },
)

// "Step 1 of 3" over the page's question
@Composable
private fun PageHead(step: Int, title: String) {
    val c = RcTheme.colors
    Column(Modifier.padding(top = 4.dp)) {
        Text(
            stringResource(R.string.your_ai_step, step),
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
            color = c.textSecondary,
        )
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = c.textPrimary,
            modifier = Modifier.semantics { heading() },
        )
    }
}

@Composable
private fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = RcTheme.colors.textSecondary)
}

// A look's sample in a square with its name under it; None shows a crossed circle
@Composable
private fun LookTile(look: YourAiLook, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier.clip(shape).selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(shape)
                .background(c.tile)
                .border(BorderStroke(if (selected) 2.5.dp else 1.dp, if (selected) c.textPrimary else c.tileLine), shape),
            contentAlignment = Alignment.Center,
        ) {
            val sample = look.sample
            if (sample == null) Icon(Icons.Rounded.Block, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(28.dp))
            else Image(painterResource(sample), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Text(
            if (look == YourAiLook.NONE) stringResource(R.string.your_ai_style_none_hint) else look.label,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 14.sp),
            color = if (selected) c.textPrimary else c.textSecondary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AllLooksSheet(chosen: YourAiLook, onPick: (YourAiLook) -> Unit, onDismiss: () -> Unit) {
    val c = RcTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.sheet,
        dragHandle = { BottomSheetDefaults.DragHandle(color = c.textTertiary) },
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = RcDimens.ScreenPadding).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.your_ai_style), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
            LookGroup.entries.forEach { group ->
                FieldLabel(stringResource(groupName(group)))
                YourAiLook.entries.filter { it.group == group }.chunked(SHEET_COLUMNS).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { look -> LookTile(look, look == chosen, { onPick(look) }, Modifier.weight(1f)) }
                        repeat(SHEET_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

private fun groupName(group: LookGroup) = when (group) {
    LookGroup.MOST -> R.string.your_ai_style_group_most
    LookGroup.DRAWN -> R.string.your_ai_style_group_drawn
    LookGroup.PAINTED -> R.string.your_ai_style_group_painted
    LookGroup.CRAFT -> R.string.your_ai_style_group_craft
    LookGroup.MOOD -> R.string.your_ai_style_group_mood
}

@Composable
private fun SavingButton() {
    val c = RcTheme.colors
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = RcDimens.ButtonHeight)
            .clip(RoundedCornerShape(RcDimens.ButtonRadius))
            .background(c.accent.copy(alpha = 0.4f))
            .semantics { contentDescription = "Saving" },
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = c.onAccent)
    }
}

@Composable
internal fun FieldLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold),
        color = RcTheme.colors.textSecondary,
    )
}

// A field in the Night stage's shape: a small label over the text, on a card
@Composable
internal fun StepField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    minLines: Int = 1,
    maxLines: Int = Int.MAX_VALUE,
) {
    val c = RcTheme.colors
    val style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium, color = c.textPrimary)
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.card).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp),
    ) {
        FieldLabel(label)
        Box(Modifier.padding(top = 4.dp)) {
            if (value.isEmpty() && placeholder != null) Text(placeholder, style = style, color = c.textSecondary)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                textStyle = style,
                cursorBrush = SolidColor(c.textPrimary),
                minLines = minLines,
                maxLines = maxLines,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            )
        }
    }
}

// The file picker's types: pictures, and zips under the names apps give them
private val ADD_TYPES = arrayOf("image/*", "application/zip", "application/x-zip-compressed", "application/octet-stream")
// PickMultipleVisualMedia refuses more than the system's limit, which is 100 on some phones
private const val MAX_PICK = 50
private const val CHECK_COLUMNS = 3
private const val SHEET_COLUMNS = 4

@Composable
private fun PreviewBoth(content: @Composable () -> Unit) {
    Column {
        listOf(false, true).forEach { dark ->
            DoomPetTheme(darkTheme = dark) {
                Box(Modifier.fillMaxWidth().background(RcTheme.colors.background).padding(RcDimens.ScreenPadding)) { content() }
            }
        }
    }
}

@Preview(name = "Your AI, describe", widthDp = 360, heightDp = 1700)
@Composable
private fun DescribePreview() = PreviewBoth {
    DescribePage(YourAiState(description = "A little yellow auto-rickshaw. People throw stones at it."), DescribeActions({}, {}, {}, {}, {}, {}, {}))
}

@Preview(name = "Your AI, add", widthDp = 360, heightDp = 1100)
@Composable
private fun AddPreview() = PreviewBoth {
    AddPage(
        YourAiState(page = YourAiPage.ADD, problem = AddProblem(null, "Picture 1 needs a plain background. Ask your AI to redraw it.", ProblemAction.REMOVE, 1)),
        AddActions({}, {}, {}, {}, {}, {}),
    )
}
