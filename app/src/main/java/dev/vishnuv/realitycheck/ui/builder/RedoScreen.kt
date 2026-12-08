package dev.vishnuv.realitycheck.ui.builder

import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.ui.components.rcPressScale
import dev.vishnuv.realitycheck.ui.components.rememberRcPress
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.stats.ShopSource
import dev.vishnuv.realitycheck.cloud.RedoState
import dev.vishnuv.realitycheck.cloud.SceneJob
import dev.vishnuv.realitycheck.ui.components.FrameTile
import dev.vishnuv.realitycheck.ui.components.NightFooter
import dev.vishnuv.realitycheck.ui.components.ProblemIcon
import dev.vishnuv.realitycheck.ui.components.ProblemLine
import dev.vishnuv.realitycheck.ui.settings.openStoreListing
import androidx.compose.ui.platform.LocalContext
import dev.vishnuv.realitycheck.ui.components.RcAccentButton
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcIconButton
import dev.vishnuv.realitycheck.ui.components.RcSecondaryButton
import dev.vishnuv.realitycheck.ui.components.RcTextAction
import dev.vishnuv.realitycheck.ui.components.RcTopBar
import dev.vishnuv.realitycheck.ui.components.rcButton
import dev.vishnuv.realitycheck.ui.components.rcContentWidth
import dev.vishnuv.realitycheck.ui.shop.ShopGo
import dev.vishnuv.realitycheck.ui.shop.ShopSheet
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlinx.coroutines.delay

// An Our AI scene's clips as rows of frames. The user selects the bad frames and pays to remake only those, or
// remakes the whole scene. The scene keeps playing its old frames until the new revision arrives. Short of
// credits, the shop opens over this screen, so the chosen frames and the note stay.
@Composable
fun RedoScreen(
    localId: String,
    onDone: () -> Unit,
    onRemakeWhole: () -> Unit,
    model: RedoViewModel = hiltViewModel(),
) {
    val state by model.state.collectAsState()
    val context = LocalContext.current
    var previewing by rememberSaveable { mutableStateOf(false) }
    var showShop by rememberSaveable { mutableStateOf(false) }
    var playingRow by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(localId) { model.open(localId) }

    RedoContent(
        state = state,
        playingRow = playingRow,
        onPlay = { name -> playingRow = if (playingRow == name) null else name },
        onBack = onDone,
        onToggle = model::toggle,
        onNote = model::setNote,
        onRetryPrice = model::refreshPrice,
        onRetryFetch = model::retryFetch,
        onRetryRedo = model::retryRedo,
        onProblem = { a ->
            when (a) {
                ProblemAction.TRY_AGAIN -> model.remake()
                ProblemAction.REMAKE -> model.remake()
                ProblemAction.MAKE_AGAIN -> onRemakeWhole()
                ProblemAction.GET_CREDITS -> showShop = true
                ProblemAction.WRITE_TO_US -> openStoreListing(context)
                ProblemAction.OK -> if (state.notHere) onDone() else model.dismissError()
                else -> model.dismissError()
            }
        },
        onPreview = { previewing = true },
        onRemakeWhole = onRemakeWhole,
        onAction = {
            when (state.action) {
                RedoAction.REMAKE -> model.remake()
                RedoAction.SHOP -> showShop = true
                RedoAction.PICK, RedoAction.WAIT -> Unit
            }
        },
    )
    if (previewing) ScenePreviewDialog(prepare = model::preview, onDismiss = { previewing = false })
    val price = state.price
    if (showShop && price != null) {
        ShopSheet(
            need = price,
            have = state.credits,
            source = ShopSource.FIX,
            routes = emptyList(),
            onRoute = {},
            onDismiss = { showShop = false },
            // Once a purchase covers the price, the sheet's button remakes the frames, its price on it like Fix's own
            go = if (state.action == RedoAction.REMAKE) ShopGo(remakeButtonText(state)) { showShop = false; model.remake() } else null,
        )
    }
}

@Composable
internal fun RedoContent(
    state: RedoUiState,
    playingRow: String?,
    onPlay: (String) -> Unit,
    onBack: () -> Unit,
    onToggle: (Int) -> Unit,
    onNote: (String) -> Unit,
    onRetryPrice: () -> Unit,
    onRetryFetch: () -> Unit,
    onPreview: () -> Unit,
    onRemakeWhole: () -> Unit,
    onAction: () -> Unit,
    onRetryRedo: () -> Unit = {},
    onProblem: (ProblemAction) -> Unit = {},
) {
    val c = RcTheme.colors
    val action = state.action
    Column(Modifier.fillMaxSize().background(c.background).statusBarsPadding()) {
        RcTopBar(
            stringResource(R.string.redo_fix_frames),
            navigation = { RcIconButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back), onBack, Modifier.minimumInteractiveComponentSize()) },
        )
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .rcContentWidth()
                .padding(horizontal = RcDimens.ScreenPadding, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            val intro = stringResource(R.string.redo_tap_the_frames_that_look)
            Text(
                if (state.name.isBlank()) intro else "${state.name}. $intro",
                style = MaterialTheme.typography.bodyMedium,
                color = c.textSecondary,
            )
            state.rows.forEach { row ->
                ClipRowView(
                    row = row,
                    thumbs = state.thumbs,
                    selected = state.selected,
                    playing = playingRow == row.name,
                    onPlay = { onPlay(row.name) },
                    onToggle = onToggle,
                )
            }
            RedoProgress(state, onRetryFetch = onRetryFetch, onRetryRedo = onRetryRedo, onPreview = onPreview, onProblem = onProblem)
            RcTextAction(
                wholeText(state.wholePrice),
                onRemakeWhole,
                Modifier.fillMaxWidth(),
                enabled = !state.busy && state.job != null,
            )
        }
        NightFooter {
            Column(Modifier.rcContentWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NoteField(state.note, onNote)
                val priced = if (state.priceFailed) priceProblem() else null
                ProblemLine(priced?.text, action = priced?.action?.label(), onAction = onRetryPrice)
                freeFixNote(state.job, state.freeFixFrames)?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), color = c.textSecondary)
                }
                RcAccentButton(
                    remakeButtonText(state),
                    onAction,
                    Modifier.fillMaxWidth(),
                    enabled = action == RedoAction.REMAKE || action == RedoAction.SHOP,
                )
            }
        }
    }
}

// Words about what went wrong with the frames, sent to the server with the remake. The whole card focuses the field.
@Composable
private fun NoteField(value: String, onValueChange: (String) -> Unit) {
    val c = RcTheme.colors
    val focus = remember { FocusRequester() }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.card)
            // A tap gesture, not clickable(): that would merge the field into one node and hide its set-text action
            .pointerInput(Unit) { detectTapGestures { focus.requestFocus() } }
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .heightIn(min = 48.dp),
    ) {
        Text(NOTE_LABEL, style = MaterialTheme.typography.labelMedium, color = c.textSecondary, modifier = Modifier.clearAndSetSemantics {})
        Box(Modifier.padding(top = 2.dp)) {
            if (value.isEmpty()) {
                Text(
                    stringResource(R.string.redo_the_spanner_floats_instead_of),
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = c.textPrimary),
                cursorBrush = SolidColor(c.textPrimary),
                maxLines = 3,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = NOTE_LABEL },
            )
        }
    }
}

private val NOTE_LABEL: String get() = str(R.string.redo_what_s_wrong_with_them)

@Composable
private fun RedoProgress(state: RedoUiState, onRetryFetch: () -> Unit, onRetryRedo: () -> Unit, onPreview: () -> Unit, onProblem: (ProblemAction) -> Unit) {
    val c = RcTheme.colors
    val redo = state.job?.redo
    val body = MaterialTheme.typography.bodyMedium
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val error = state.error
        ProblemLine(
            error?.text,
            head = error?.head,
            action = error?.action?.label(),
            onAction = error?.action?.let { a -> { onProblem(a) } },
            icon = if (error?.offline == true) ProblemIcon.OFFLINE else ProblemIcon.ALERT,
        )
        // A failed fix shows until the same frames are picked again
        val failed = if (redo?.status == "failed" && state.selected.isEmpty() && !state.fixed && !state.fetchFailed) redoFailure(redo.error, redo.refunded) else null
        when {
            state.starting -> Text(stringResource(R.string.redo_starting), style = body, color = c.textSecondary)
            redo?.running == true -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(Modifier.size(18.dp), color = c.textSecondary, strokeWidth = 2.dp)
                Text(
                    stringResource(R.string.redo_fixing_of_frames_you_can, redo.framesDone, redo.frames.size),
                    style = body.copy(fontFeatureSettings = "tnum"),
                    color = c.textSecondary,
                )
            }
            state.fetchFailed -> ProblemLine(
                stringResource(R.string.redo_fetch),
                action = stringResource(R.string.problem_try_again),
                onAction = onRetryFetch,
            )
            state.fixed -> {
                Text(stringResource(R.string.redo_your_new_frames_are_in), style = body, color = c.textPrimary)
                RcSecondaryButton(stringResource(R.string.redo_preview), onPreview, Modifier.fillMaxWidth())
            }
            failed != null -> ProblemLine(
                failed.text,
                head = failed.head,
                action = failed.action?.label(),
                onAction = onRetryRedo,
            )
        }
    }
}

@Composable
private fun ClipRowView(
    row: ClipRow,
    thumbs: Map<Int, ImageBitmap>,
    selected: Set<Int>,
    playing: Boolean,
    onPlay: () -> Unit,
    onToggle: (Int) -> Unit,
) {
    val c = RcTheme.colors
    val title = clipTitle(row.name)
    val count = row.frames.size
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                buildAnnotatedString {
                    append(title)
                    withStyle(SpanStyle(color = c.textSecondary)) { append(" · $count ${if (count == 1) "frame" else "frames"}") }
                },
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                color = c.textPrimary,
            )
            if (row.playing.size > 1) PlayPill(playing, "${if (playing) "Stop" else "Play"} $title", onPlay)
        }
        if (playing) LoopingClip(row, thumbs)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.frames.forEach { frame ->
                FrameTile(
                    image = thumbs[frame],
                    description = stringResource(R.string.redo_frame, frame + 1),
                    modifier = Modifier.size(FRAME_DP.dp),
                    selected = frame in selected,
                    onClick = { onToggle(frame) },
                )
            }
        }
    }
}

// 32 dp to look at; minimumInteractiveComponentSize makes the touch target 48 dp
@Composable
private fun PlayPill(playing: Boolean, label: String, onClick: () -> Unit) {
    val c = RcTheme.colors
    val press = rememberRcPress()
    Row(
        Modifier
            .rcPressScale(press)
            .minimumInteractiveComponentSize()
            .heightIn(min = 32.dp)
            .clip(CircleShape)
            .background(c.card)
            .rcButton(label, press = press, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(if (playing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, contentDescription = null, tint = c.textPrimary, modifier = Modifier.size(14.dp))
        Text(if (playing) stringResource(R.string.redo_stop) else stringResource(R.string.redo_play), style = MaterialTheme.typography.labelMedium, color = c.textPrimary, maxLines = 1)
    }
}

// Runs only while its row is playing, and stops with the screen
@Composable
private fun LoopingClip(row: ClipRow, thumbs: Map<Int, ImageBitmap>) {
    var at by remember(row) { mutableIntStateOf(0) }
    LaunchedEffect(row) {
        while (true) {
            delay((1000 / row.fps).toLong())
            at = (at + 1) % row.playing.size
        }
    }
    FrameTile(thumbs[row.playing[at]], stringResource(R.string.redo_playing, clipTitle(row.name)), Modifier.size(PLAY_DP.dp))
}

private const val FRAME_DP = 72
private const val PLAY_DP = 96

private fun previewState(): RedoUiState {
    val job = SceneJob(
        id = "j", status = "done", description = str(R.string.redo_a_robot_people_throw_spanners), style = "cartoon", frames = 10, hasPhoto = false,
        framesDone = 10, framesTotal = 10, revision = 1, packPath = null, error = null, refunded = false,
        createdAtMillis = 0, redo = RedoState("r", emptyList(), "done", 0, null, false), ultra = false, freeFixUsed = false,
    )
    return RedoUiState(
        localId = "x",
        name = "Robot",
        freeFixFrames = 3,
        rows = listOf(
            ClipRow("pristine_idle", listOf(0, 1), listOf(0, 1), 2f),
            ClipRow("first_strike", listOf(2, 3, 4, 5, 6), listOf(2, 3, 4, 5, 6), 8f),
            ClipRow("spanner", listOf(7), listOf(7), 1f),
        ),
        selected = setOf(3, 4, 5),
        price = 0,
        wholePrice = 6,
        credits = 4,
        job = job,
    )
}

@Composable
private fun RedoPreview(dark: Boolean) = DoomPetTheme(darkTheme = dark) {
    val art = ImageBitmap.imageResource(R.drawable.style_cartoon)
    val state = previewState().let { s -> s.copy(thumbs = (0..7).associateWith { art }) }
    RedoContent(state, "first_strike", {}, {}, {}, {}, {}, {}, {}, {}, {})
}

@Preview(name = "Fix frames, light", widthDp = 390, heightDp = 800)
@Composable
private fun RedoLight() = RedoPreview(false)

@Preview(name = "Fix frames, dark", widthDp = 390, heightDp = 800)
@Composable
private fun RedoDark() = RedoPreview(true)
