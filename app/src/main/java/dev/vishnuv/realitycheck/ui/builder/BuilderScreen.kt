package dev.vishnuv.realitycheck.ui.builder

import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.R
import androidx.compose.ui.res.stringResource
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import dev.vishnuv.realitycheck.cloud.SceneJob
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.market.OFFLINE_HEAD
import dev.vishnuv.realitycheck.ui.components.ProblemIcon
import dev.vishnuv.realitycheck.ui.components.ProblemLine
import dev.vishnuv.realitycheck.ui.market.CANT_REACH
import dev.vishnuv.realitycheck.ui.components.RcConfirmDialog
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcSegmented
import dev.vishnuv.realitycheck.ui.components.RcTopBar
import dev.vishnuv.realitycheck.ui.components.findActivity
import dev.vishnuv.realitycheck.ui.scenes.ReportSheet
import dev.vishnuv.realitycheck.ui.scenes.SceneFacts
import dev.vishnuv.realitycheck.ui.scenes.deleteCopy
import dev.vishnuv.realitycheck.ui.theme.RcTheme

private const val OUR_AI = 0
private const val YOUR_AI = 1

// A new scene: made by Our AI, or brought in from the user's own. remaking: the installed scene whose whole
// scene is being made again. The screen follows the job: composer, being made, then ready; the last two draw
// their own bars.
@Composable
fun BuilderScreen(
    onDone: (String?) -> Unit,
    remaking: String? = null,
    onFixFrames: ((String) -> Unit)? = null,
    onImport: () -> Unit = {},
    // The new scene was reported, then deleted from the thank-you
    onDeleteScene: (String) -> Unit = {},
    // Pictures were shared in from another app
    startOnYourAi: Boolean = false,
    // Make it mine: the market listing whose idea both tabs start from
    fromListing: String? = null,
    // Open the photo picker on arrival, once ("Add your photo" in the Make it mine sheet)
    pickPhoto: Boolean = false,
    // Make it on a computer with the Scene Kit, from the Your AI tab
    onSceneKit: () -> Unit = {},
    model: MakeViewModel = hiltViewModel(),
    yourAi: YourAiViewModel = hiltViewModel(),
) {
    val state by model.state.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(if (startOnYourAi) YOUR_AI else OUR_AI) }
    var previewing by rememberSaveable { mutableStateOf(false) }
    // Opened and left here, not in the composer: the composer is off screen while the job is made, and leaving it
    // must not clear a scene that is ready
    LaunchedEffect(remaking, fromListing) { model.open(remaking, fromListing) }
    // Left for good only: a rotation, a theme or font change rebuilds the screen and must keep a ready or failed job
    val context = LocalContext.current
    DisposableEffect(Unit) { onDispose { if (context.findActivity()?.isChangingConfigurations != true) model.left() } }
    var photoAsked by rememberSaveable { mutableStateOf(false) }
    // The listing comes once, through the Make model. Your AI is filled from it only when that's the way in use, and
    // a Make that isn't from a listing drops what a listing put there (the Your AI model outlives this screen).
    val listing = state.fromListing
    LaunchedEffect(fromListing) { if (fromListing == null) yourAi.leaveListing() }
    LaunchedEffect(listing, tab) {
        if (listing != null && listing.id == fromListing && tab == YOUR_AI) yourAi.fromListing(listing)
    }
    val c = RcTheme.colors

    // A job's screens show on the Our AI side; on Your AI the tabs stay reachable, and switching back shows the job
    val phase = if (remaking != null || tab == OUR_AI) state.phase else MakePhase.Compose
    // The photo is asked for in the composer only. A screen that opens in a job's phase, or whose composer falls back
    // from one, has the ask used up, so the picker can't open unasked later. Read from the model at run time: the open
    // above has just cleared a finished job, and the composition's phase may still show it.
    LaunchedEffect(phase) {
        val now = if (remaking != null || tab == OUR_AI) model.state.value.phase else MakePhase.Compose
        if (pickPhoto && !photoAsked && now !is MakePhase.Compose) photoAsked = true
    }
    when (phase) {
        MakePhase.Compose -> Column(
            Modifier
                .fillMaxSize()
                .background(c.background)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        ) {
            RcTopBar(
                title = if (remaking != null) stringResource(R.string.builder_remake_whole_scene) else if (fromListing != null) stringResource(R.string.builder_make_it_mine) else stringResource(R.string.builder_make_a_scene),
                navigation = { BackButton { onDone(null) } },
            )
            val showYourAi = remaking == null && tab == YOUR_AI
            if (remaking == null) {
                RcSegmented(
                    listOf(stringResource(R.string.builder_our_ai), stringResource(R.string.builder_your_ai_free)),
                    selected = tab,
                    onSelect = { tab = it },
                    modifier = Modifier.padding(horizontal = RcDimens.ScreenPadding),
                )
            }
            // The listing couldn't be had: the market's line, over a composer that still works
            val offline = state.listingProblem != null && state.listingProblem == CANT_REACH
            ProblemLine(
                state.listingProblem,
                Modifier.fillMaxWidth().padding(start = RcDimens.ScreenPadding, end = RcDimens.ScreenPadding, top = 4.dp),
                head = if (offline) OFFLINE_HEAD else null,
                icon = if (offline) ProblemIcon.OFFLINE else ProblemIcon.ALERT,
            )
            if (showYourAi) {
                // This body has no footer, so it keeps clear of the gesture bar and the keyboard itself
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                        .verticalScroll(rememberScrollState())
                        .padding(RcDimens.ScreenPadding),
                ) {
                    YourAiTab(onDone, onImport, onSceneKit, yourAi)
                }
            } else {
                OurAiTab(
                    remaking = remaking,
                    onDone = onDone,
                    onFixFrames = onFixFrames,
                    onYourAi = {
                        if (listing != null) yourAi.fromListing(listing) else yourAi.prefill(state.description, state.style)
                        tab = YOUR_AI
                    },
                    modifier = Modifier.weight(1f),
                    askPhoto = pickPhoto && !photoAsked && phase == MakePhase.Compose,
                    onPhotoAsked = { photoAsked = true },
                    model = model,
                )
            }
        }

        is MakePhase.Waiting -> Waiting(state, phase.job, null, model, onBack = { onDone(null) })

        // A scene that won't come to the phone is left with Back, which clears it and returns to the composer
        is MakePhase.Arriving -> Waiting(
            state, state.job, phase, model,
            onBack = { if (phase.failed) model.left() else onDone(null) },
        )

        is MakePhase.Ready -> {
            val id = phase.localId
            val job = state.job
            val prepare = remember<suspend (Int) -> PreparedScene?>(id, job?.revision) { { px -> model.preview(id, px) } }
            var reporting by rememberSaveable(id) { mutableStateOf(false) }
            var confirming by rememberSaveable(id) { mutableStateOf(false) }
            ReadyScreen(
                name = state.madeName ?: stringResource(R.string.builder_your_scene),
                kind = briefLine(job?.let(::styleOf) ?: state.style, framesOf(job, state), null),
                prepare = prepare,
                onUse = { model.finish(); onDone(id) },
                onPreview = { previewing = true },
                // The next Make starts empty, not with this scene's words and photo
                onFix = onFixFrames?.let { fix -> { model.finish(); fix(id) } },
                onReport = { reporting = true },
                onBack = { model.finish(); onDone(null) },
            )
            if (previewing) ScenePreviewDialog(prepare = prepare, onDismiss = { previewing = false })
            if (reporting) {
                ReportSheet(
                    localId = id,
                    onDelete = {
                        reporting = false
                        confirming = true
                    },
                    onDismiss = { reporting = false },
                )
            }
            if (confirming) {
                val copy = deleteCopy(state.madeName ?: stringResource(R.string.builder_this_scene), SceneFacts(id, ourAi = true, style = null, paid = job?.price, canFix = false, remakeRunning = false))
                RcConfirmDialog(
                    copy.title,
                    copy.text,
                    keepText = stringResource(R.string.builder_keep_it),
                    goText = stringResource(R.string.builder_delete),
                    onKeep = { confirming = false },
                    onGo = {
                        confirming = false
                        model.finish()
                        onDeleteScene(id)
                    },
                )
            }
        }
    }
}

@Composable
private fun Waiting(state: MakeState, job: SceneJob?, arriving: MakePhase.Arriving?, model: MakeViewModel, onBack: () -> Unit) {
    val frames = framesOf(job, state)
    WaitingScreen(
        job = job,
        arriving = arriving,
        // A job picked up again has no words in the state; it brings its own
        words = state.description.ifBlank { job?.description.orEmpty() },
        briefLine = briefLine(job?.let(::styleOf) ?: state.style, frames, job?.price),
        photo = state.photoThumb ?: state.briefPhoto,
        // No times from the server, no line
        waitLine = waitRange(state.waitMinutes, frames)?.let(::waitLine) ?: "",
        onRetryFetch = model::retryFetch,
        onBack = onBack,
    )
}

private fun styleOf(job: SceneJob): KitStyle = KitStyle.entries.firstOrNull { it.name == job.style } ?: KitStyle.CARTOON

private fun framesOf(job: SceneJob?, state: MakeState): Int =
    job?.framesTotal?.takeIf { it > 0 } ?: job?.frames?.takeIf { it > 0 } ?: state.frames ?: 0

internal fun copyPrompt(context: Context, prompt: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(str(R.string.builder_doompet_prompt), prompt))
}

// An image the user copied (an AI app's Copy, a browser's copy image)
internal fun clipboardImage(context: Context): Uri? {
    val clip = context.getSystemService(ClipboardManager::class.java).primaryClip ?: return null
    if ((0 until clip.description.mimeTypeCount).none { clip.description.getMimeType(it).startsWith("image/") }) return null
    return (0 until clip.itemCount).firstNotNullOfOrNull { clip.getItemAt(it).uri }
}
