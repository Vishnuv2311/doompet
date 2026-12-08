package dev.vishnuv.realitycheck.ui.builder

import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.ui.components.rcClickable
import dev.vishnuv.realitycheck.ui.components.rcPressScale
import dev.vishnuv.realitycheck.ui.components.rememberRcPress
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.stats.ShopSource
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import dev.vishnuv.realitycheck.cloud.SceneIdea
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import dev.vishnuv.realitycheck.market.asSource
import dev.vishnuv.realitycheck.market.credit
import dev.vishnuv.realitycheck.ui.components.NightFooter
import dev.vishnuv.realitycheck.ui.components.ProblemIcon
import dev.vishnuv.realitycheck.ui.components.ProblemLine
import dev.vishnuv.realitycheck.ui.components.ProblemMark
import dev.vishnuv.realitycheck.ui.components.ProblemSheet
import dev.vishnuv.realitycheck.ui.settings.openStoreListing
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.remember
import dev.vishnuv.realitycheck.ui.market.NO_IDEA
import dev.vishnuv.realitycheck.ui.components.RcAccentButton
import dev.vishnuv.realitycheck.ui.components.RcChoiceChip
import dev.vishnuv.realitycheck.ui.components.RcDialog
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcSwitch
import dev.vishnuv.realitycheck.ui.components.RcTextAction
import dev.vishnuv.realitycheck.ui.components.rcButton
import dev.vishnuv.realitycheck.ui.components.tile
import dev.vishnuv.realitycheck.ui.components.tileLine
import dev.vishnuv.realitycheck.ui.shop.FreeRoute
import dev.vishnuv.realitycheck.ui.shop.ShopGo
import dev.vishnuv.realitycheck.ui.shop.ShopSheet
import dev.vishnuv.realitycheck.ui.theme.RcTheme

private val FIELD_RADIUS = RoundedCornerShape(20.dp)
private const val FRAME_COLUMNS = 3

// The composer: words and/or a photo, a style, a frame count, then Make. The screen around it (BuilderScreen) opens
// and leaves the model, because the waiting and ready screens replace this one while the job lives.
// onDone and onFixFrames are the screen's; the composer itself only needs onYourAi.
@Suppress("UNUSED_PARAMETER")
@Composable
fun OurAiTab(
    remaking: String?,
    onDone: (String?) -> Unit,
    onFixFrames: ((String) -> Unit)?,
    onYourAi: () -> Unit,
    modifier: Modifier = Modifier,
    // Open the photo picker now, once (the sheet's "Add your photo" brought the user here); onPhotoAsked marks it done
    askPhoto: Boolean = false,
    onPhotoAsked: () -> Unit = {},
    model: MakeViewModel = hiltViewModel(),
) {
    val state by model.state.collectAsState()
    val context = LocalContext.current
    var shopOpen by rememberSaveable { mutableStateOf(false) }
    var ultraInfo by rememberSaveable { mutableStateOf(false) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) model.setPhoto(uri)
    }
    LaunchedEffect(askPhoto) {
        if (askPhoto) {
            onPhotoAsked()
            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }
    val action = state.action
    val pickPhoto = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    // What a problem's button does here
    val onProblem: (ProblemAction) -> Unit = { a ->
        when (a) {
            // Signing in failed, or Make did
            ProblemAction.TRY_AGAIN -> if (action == MakeAction.SIGN_IN) model.signIn(context) else model.make()
            ProblemAction.MAKE -> model.make()
            ProblemAction.GET_CREDITS -> shopOpen = true
            ProblemAction.SIGN_IN -> model.signIn(context)
            // The store listing carries the developer's contact
            ProblemAction.WRITE_TO_US -> openStoreListing(context)
            ProblemAction.PICK_PHOTO -> pickPhoto()
            ProblemAction.MAKE_AGAIN -> model.makeAgain()
            ProblemAction.CHANGE_WORDS -> model.changeWords()
            else -> model.dismissError()
        }
    }
    val wordsFocus = remember { FocusRequester() }
    // One shot: reset once used, so a rotation or a return to the tab doesn't open the keyboard again
    LaunchedEffect(state.focusWords) {
        if (state.focusWords > 0) {
            runCatching { wordsFocus.requestFocus() }
            model.wordsFocused()
        }
    }
    // The failed job's buttons, on its card and its sheet
    val failureButtons = state.failure?.let { failureButtons(it.refused, state.failureFromListing, yourAi = remaking == null) }
    val labelOf: (ProblemAction) -> String = { a -> if (a == ProblemAction.MAKE_AGAIN) againLabel(state) else a.label() }
    val onFailure: (ProblemAction) -> Unit = { a ->
        when (a) {
            ProblemAction.MAKE_AGAIN -> model.makeAgain()
            ProblemAction.CHANGE_WORDS -> model.changeWords()
            // A new photo: the refused one stays out of the next Make
            ProblemAction.PICK_PHOTO -> { model.dismissFailure(); model.setPhoto(null); pickPhoto() }
            ProblemAction.YOUR_AI -> { model.dismissFailure(); onYourAi() }
            else -> model.dismissFailure()
        }
    }
    // The "fewer frames" route needs the price of the smaller counts; ask when the sheet opens, also after a restore
    LaunchedEffect(shopOpen) { if (shopOpen) model.quoteStops() }
    val pad = Modifier.padding(horizontal = RcDimens.ScreenPadding)

    Column(modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            state.failure?.let {
                Spacer(Modifier.height(8.dp))
                // A listing's copy has no words of the person's own to change
                if (failureButtons != null) FailureCard(it, failureButtons, labelOf, onFailure, pad)
            }
            Spacer(Modifier.height(16.dp))
            // Make it mine: the listing's idea stands in for the words, and can't be changed
            val listing = state.fromListing
            if (listing != null) {
                IdeaCard(listing.asSource().credit, listing.idea, pad, problem = if (canMakeWithOurAi(listing)) null else NO_IDEA)
                Spacer(Modifier.height(12.dp))
            } else if (state.listingLoading) {
                IdeaCard(stringResource(R.string.our_ai_tab_getting_the_scene), "", pad)
                Spacer(Modifier.height(12.dp))
            } else {
                WordsField(state.description, model::setDescription, pad.focusRequester(wordsFocus))
                if (state.photo == null && wordsTooShort(state.description)) MoreWordsLine(pad.padding(top = 8.dp))
                Suggestions(state.ideas, onPick = model::setDescription, onMore = model::moreIdeas)
                Spacer(Modifier.height(4.dp))
            }
            PhotoRow(
                state,
                onAdd = pickPhoto,
                onRemove = { model.setPhoto(null) },
                modifier = pad,
            )
            Problem(state.photoProblem, onProblem, pad, icon = ProblemIcon.PICTURE)
            if (listing != null) {
                Label(stringResource(R.string.our_ai_tab_style))
                FixedStyle(listing.style, pad)
            } else {
                StylePicker(
                    chosen = state.style.look(),
                    onPick = { look -> look.style?.let(model::setStyle) },
                    withNone = false,
                    heading = { Text(stringResource(R.string.our_ai_tab_style), style = MaterialTheme.typography.labelMedium, color = RcTheme.colors.textSecondary) },
                    modifier = Modifier.padding(top = 24.dp),
                    edge = PaddingValues(horizontal = RcDimens.ScreenPadding),
                )
            }
            Label(stringResource(R.string.our_ai_tab_frames), end = stringResource(R.string.our_ai_tab_more_frames_smoother_moves))
            FramesSection(state, onPick = model::setFrames, onRetry = model::refreshPrice, modifier = pad)
            // A listing's copy is made the normal way, several frames to a sheet
            if (listing == null && !state.listingLoading) {
                Spacer(Modifier.height(12.dp))
                UltraRow(state.ultra, onInfo = { ultraInfo = true }, onChange = model::setUltra, modifier = pad)
            }
            Spacer(Modifier.height(16.dp))
        }
        NightFooter {
            footerLine(state)?.let {
                Text(
                    boldNumber(it),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = RcTheme.colors.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                )
            }
            RcAccentButton(
                // Starting keeps the price on the button, with a spinner after it
                makeButtonText(if (state.starting) state.copy(starting = false) else state),
                busy = state.starting,
                onClick = {
                    when (action) {
                        MakeAction.SIGN_IN -> model.signIn(context)
                        MakeAction.MAKE -> model.make()
                        MakeAction.SHOP -> shopOpen = true
                        else -> {}
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = action in setOf(MakeAction.SIGN_IN, MakeAction.MAKE, MakeAction.SHOP),
            )
            // Right under the button that was tapped
            Problem(state.error, onProblem, Modifier.padding(top = 2.dp), icon = if (state.error?.offline == true) ProblemIcon.OFFLINE else ProblemIcon.ALERT)
        }
    }

    val price = state.price
    if (shopOpen && price != null) {
        // A remake has no Your AI tab to go to
        val routes = freeRoutes(state).filter { remaking == null || it != FreeRoute.YourAi }
        ShopSheet(
            need = price,
            have = state.credits,
            source = ShopSource.MAKE,
            routes = routes,
            onRoute = { route ->
                shopOpen = false
                when (route) {
                    // Nothing is spent: the user taps Make again
                    is FreeRoute.FewerFrames -> model.setFrames(route.frames)
                    FreeRoute.YourAi -> onYourAi()
                }
            },
            onDismiss = { shopOpen = false },
            // Once a purchase covers the price, the sheet's button makes the scene, its price on it like Make's own
            go = if (action == MakeAction.MAKE) ShopGo(makeButtonText(state)) { shopOpen = false; model.make() } else null,
        )
    }
    // A paid scene that failed stops the person once, when the failure comes; the card stays after
    val failure = state.failure
    if (failure != null && failureButtons != null && state.failureSheet) {
        val second = failureButtons.secondary
        ProblemSheet(
            head = failure.head,
            text = failure.text,
            primary = labelOf(failureButtons.primary),
            onPrimary = { onFailure(failureButtons.primary) },
            onDismiss = model::dismissFailureSheet,
            secondary = second?.let(labelOf),
            onSecondary = second?.let { a -> { onFailure(a) } },
            accent = true,
        )
    }
    if (ultraInfo) {
        RcDialog(
            title = stringResource(R.string.our_ai_tab_ultra_thinking),
            onDismissRequest = { ultraInfo = false },
            confirmText = stringResource(R.string.problem_ok),
            onConfirm = { ultraInfo = false },
        ) {
            Text(
                stringResource(R.string.our_ai_tab_draws_each_frame_on_its),
                style = MaterialTheme.typography.bodyMedium,
                color = RcTheme.colors.textSecondary,
            )
        }
    }
}

// The balance line with its number in bold
private fun boldNumber(text: String): AnnotatedString = buildAnnotatedString {
    var last = 0
    Regex("\\d+").findAll(text).forEach { m ->
        append(text.substring(last, m.range.first))
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(m.value) }
        last = m.range.last + 1
    }
    append(text.substring(last))
}

// A builder problem as a line, with its button
@Composable
private fun Problem(problem: ProblemCopy?, onAction: (ProblemAction) -> Unit, modifier: Modifier = Modifier, icon: ProblemIcon = ProblemIcon.ALERT) {
    val action = problem?.action
    ProblemLine(
        text = problem?.text,
        modifier = modifier,
        head = problem?.head,
        action = action?.label(),
        onAction = action?.let { { onAction(it) } },
        icon = icon,
    )
}

// The failed job at the top of the composer: the mark, what happened, and the way on (failureButtons: a refusal is
// never made again as it was)
@Composable
private fun FailureCard(
    failure: JobFailure,
    buttons: FailureButtons,
    labelOf: (ProblemAction) -> String,
    onAction: (ProblemAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = RcTheme.colors
    Column(
        modifier
            .fillMaxWidth()
            .clip(FIELD_RADIUS)
            .background(c.card)
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProblemMark(size = 44.dp)
            Column(Modifier.weight(1f)) {
                Text(failure.head, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                Text(failure.text, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary, modifier = Modifier.padding(top = 2.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
        RcAccentButton(labelOf(buttons.primary), { onAction(buttons.primary) }, Modifier.fillMaxWidth())
        buttons.secondary?.let { a -> RcTextAction(labelOf(a), { onAction(a) }, Modifier.fillMaxWidth()) }
    }
}

@Composable
private fun Label(text: String, end: String? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = RcDimens.ScreenPadding, end = RcDimens.ScreenPadding, top = 24.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = RcTheme.colors.textSecondary)
        if (end != null) Text(end, style = MaterialTheme.typography.labelMedium, color = RcTheme.colors.textSecondary)
    }
}

@Composable
private fun WordsField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    // The label and the hint sit inside the field, so the whole card is the field and one node for a screen reader
    BasicTextField(
        value = value,
        onValueChange = onChange,
        minLines = 2,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.textPrimary),
        cursorBrush = SolidColor(c.textPrimary),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(FIELD_RADIUS)
                    .background(c.card)
                    .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp),
            ) {
                Text(
                    stringResource(R.string.our_ai_tab_what_gets_hit_and_with),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = c.textSecondary,
                )
                Box(Modifier.padding(top = 4.dp)) {
                    if (value.isEmpty()) {
                        Text(stringResource(R.string.our_ai_tab_my_red_car_kids_throw), style = MaterialTheme.typography.bodyLarge, color = c.textSecondary)
                    }
                    inner()
                }
            }
        },
    )
}

// A listing's idea in place of the words field: who it is from, then the idea itself. Read only, one node to a
// screen reader.
@Composable
private fun IdeaCard(credit: String, idea: String, modifier: Modifier = Modifier, problem: String? = null) {
    val c = RcTheme.colors
    Column(
        modifier
            .fillMaxWidth()
            .clip(FIELD_RADIUS)
            .background(c.card)
            .semantics(mergeDescendants = true) {}
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp),
    ) {
        Text(credit, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = c.textSecondary)
        if (idea.isNotBlank()) {
            Text(idea, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary, modifier = Modifier.padding(top = 4.dp))
        }
        ProblemLine(problem)
    }
}

// The listing's style, which its copy keeps
@Composable
private fun FixedStyle(style: KitStyle, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    val tileShape = RoundedCornerShape(14.dp)
    Row(
        modifier
            .fillMaxWidth()
            .clip(FIELD_RADIUS)
            .background(c.card)
            .semantics(mergeDescendants = true) {}
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(64.dp).clip(tileShape).background(c.tile).border(BorderStroke(1.dp, c.tileLine), tileShape),
            contentAlignment = Alignment.Center,
        ) {
            Image(painterResource(style.sample()), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.size(58.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(style.label, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
            Text(
                stringResource(R.string.our_ai_tab_same_style_as_theirs),
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun Suggestions(ideas: List<SceneIdea>, onPick: (String) -> Unit, onMore: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = RcDimens.ScreenPadding, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // First, so it's in sight however long the ideas are
        MoreIdeasChip(onMore)
        ideas.forEach { idea -> RcChoiceChip(idea.label, selected = false, onClick = { onPick(idea.words) }) }
    }
}

@Composable
private fun MoreIdeasChip(onClick: () -> Unit) {
    val c = RcTheme.colors
    val press = rememberRcPress()
    Row(
        Modifier
            .rcPressScale(press)
            .height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(c.ink)
            .rcClickable(press, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = c.onInk, modifier = Modifier.size(18.dp))
        Text(stringResource(R.string.our_ai_tab_more_ideas), style = MaterialTheme.typography.labelLarge, color = c.onInk, maxLines = 1)
    }
}

@Composable
private fun PhotoRow(state: MakeState, onAdd: () -> Unit, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    val hasPhoto = state.photo != null
    // From a listing the photo is the victim, so it is needed
    val remix = state.fromListing != null
    val title = if (hasPhoto) stringResource(R.string.our_ai_tab_photo_added) else if (remix) stringResource(R.string.our_ai_tab_add_your_photo) else stringResource(R.string.our_ai_tab_add_a_photo)
    val line = if (remix) stringResource(R.string.our_ai_tab_needed_your_photo_becomes_the) else stringResource(R.string.our_ai_tab_optional_the_scene_is_drawn)
    val press = rememberRcPress()
    Row(
        modifier
            .rcPressScale(press)
            .fillMaxWidth()
            .clip(FIELD_RADIUS)
            .background(c.card)
            // With no photo the whole row is the button; with one, only the X is (no button inside a button)
            .then(if (hasPhoto) Modifier else Modifier.rcButton("$title. $line", press = press, onClick = onAdd))
            .padding(start = 10.dp, top = 10.dp, bottom = 10.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val thumb = state.photoThumb
        val tileShape = RoundedCornerShape(14.dp)
        Box(
            Modifier.size(64.dp).clip(tileShape).background(c.tile).border(BorderStroke(1.dp, c.tileLine), tileShape),
            contentAlignment = Alignment.Center,
        ) {
            if (thumb != null) {
                Image(thumb, contentDescription = stringResource(R.string.our_ai_tab_your_photo), contentScale = ContentScale.Crop, modifier = Modifier.size(64.dp))
            } else if (!hasPhoto) {
                Icon(Icons.Rounded.Image, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(28.dp))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
            Text(line, style = MaterialTheme.typography.bodySmall, color = c.textSecondary, modifier = Modifier.padding(top = 2.dp))
        }
        if (hasPhoto) {
            // 44 dp to look at, 48 dp to touch
            val press = rememberRcPress()
            Box(
                Modifier
                    .rcPressScale(press)
                    .minimumInteractiveComponentSize()
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .rcButton(stringResource(R.string.our_ai_tab_remove_photo), press = press, onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Close, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun FramesSection(state: MakeState, onPick: (Int) -> Unit, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.stops.isEmpty()) {
            if (!state.priceFailed) {
                Text(stringResource(R.string.our_ai_tab_getting_what_s_on_offer), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            }
        } else {
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.stops.chunked(FRAME_COLUMNS).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { frames -> FrameCountTile(frames, state.frames == frames, onPick, Modifier.weight(1f)) }
                        // A short last row keeps the tiles' width
                        repeat(FRAME_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        // The frame counts and the price come from the server; either can fail
        Problem(if (state.priceFailed) priceProblem() else null, { onRetry() })
    }
}

@Composable
private fun FrameCountTile(frames: Int, selected: Boolean, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .heightIn(min = 52.dp)
            .clip(shape)
            .background(c.card)
            .then(if (selected) Modifier.border(BorderStroke(2.5.dp, c.ring), shape) else Modifier)
            .selectable(selected = selected, role = Role.RadioButton, onClick = { onPick(frames) }),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            "$frames",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
            color = c.textPrimary,
        )
        Text(
            "frames",
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
            color = c.textSecondary,
        )
    }
}

@Composable
private fun UltraRow(on: Boolean, onInfo: () -> Unit, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .clip(FIELD_RADIUS)
            .background(c.card)
            .padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.our_ai_tab_ultra_thinking), style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                // 18 dp to look at, 48 dp to touch
                Box(
                    Modifier
                        .minimumInteractiveComponentSize()
                        .clickable(role = Role.Button, onClick = onInfo)
                        .semantics { contentDescription = str(R.string.our_ai_tab_about_ultra_thinking) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(18.dp))
                }
            }
            Text(stringResource(R.string.our_ai_tab_draws_each_frame_on_its_2), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        }
        // The switch has no text of its own: the box gives it its name
        Box(Modifier.semantics(mergeDescendants = true) { contentDescription = str(R.string.our_ai_tab_ultra_thinking) }) {
            RcSwitch(on, onChange, Modifier.minimumInteractiveComponentSize())
        }
    }
}
