package dev.vishnuv.realitycheck.ui.builder

import dev.vishnuv.realitycheck.ui.components.rcEdge
import dev.vishnuv.realitycheck.ui.components.RollingNumber
import dev.vishnuv.realitycheck.ui.components.RcCheckBadge
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.animation.core.tween
import androidx.compose.animation.Crossfade
import dev.vishnuv.realitycheck.util.str
import androidx.compose.ui.res.stringResource
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.plus
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.cloud.SceneJob
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.ui.components.ProblemLine
import dev.vishnuv.realitycheck.ui.components.NightFooter
import dev.vishnuv.realitycheck.ui.components.RcAccentButton
import dev.vishnuv.realitycheck.ui.components.RcCard
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcIconButton
import dev.vishnuv.realitycheck.ui.components.RcProgressBar
import dev.vishnuv.realitycheck.ui.components.RcTopBar
import dev.vishnuv.realitycheck.ui.components.rcContentWidth
import dev.vishnuv.realitycheck.ui.home.Stage
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme

// The stage area is the home's spotlight with no pet in it: a scene that never loads leaves the light alone
private val NoPet: suspend (Int) -> PreparedScene? = { null }

// The light is a small pool behind the number. The lines of grey text sit outside it, where it has faded to the page.
// The stage is at least 318 dp and grows with the text. The light follows the number: its radius (0.74 of
// its size) reaches the number's half height plus LIGHT_REACH, which stops just short of the "of N frames
// drawn" line, 38 dp under the number.
private val STAGE_MIN = 318.dp
private val LINE_TO_NUMBER = 67.dp
private val NUMBER_TO_OF = 38.dp
private val LIGHT_MIN = 110.dp
private val LIGHT_REACH = 44.dp
private const val LIGHT_RADIUS_SHARE = 0.74f
private const val LIGHT_DROP_SHARE = 0.1f
// Where the number's middle is at font scale 1, until it has been measured
private val DEFAULT_NUMBER_MID = 165.dp

/**
 * A job that is being made. [job] is null until the first read of a job picked up again; [arriving] is set
 * once the job is done and its scene is on its way to this phone (or failed to come). [words] is what the
 * user asked for, [briefLine] the style, frames and price under it.
 */
@Composable
fun WaitingScreen(
    job: SceneJob?,
    arriving: MakePhase.Arriving?,
    words: String,
    briefLine: String,
    photo: ImageBitmap?,
    waitLine: String,
    onRetryFetch: () -> Unit,
    onBack: () -> Unit,
) {
    val c = RcTheme.colors
    BackHandler(onBack = onBack)
    val done = job?.framesDone ?: 0
    val total = job?.framesTotal ?: 0
    val progress = when {
        arriving != null -> 1f
        total > 0 -> done.toFloat() / total
        else -> 0f
    }
    Column(Modifier.fillMaxSize().background(c.background)) {
        RcTopBar(
            title = stringResource(R.string.waiting_being_made),
            navigation = { BackButton(onBack) },
            modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        )
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            WaitingStage(done, total)
            Column(
                Modifier
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .rcContentWidth()
                    .padding(horizontal = RcDimens.ScreenPadding),
            ) {
                Spacer(Modifier.height(16.dp))
                RcProgressBar(
                    progress,
                    Modifier.semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress.coerceIn(0f, 1f), 0f..1f) },
                )
                Spacer(Modifier.height(16.dp))
                JobSteps(done, total, arriving)
                Spacer(Modifier.height(12.dp))
                Status(arriving, waitLine, onRetryFetch)
                Spacer(Modifier.height(24.dp))
                BriefCard(words, briefLine, photo)
                Spacer(Modifier.height(16.dp))
            }
        }
        NotifyFooter()
    }
}

@Composable
private fun WaitingStage(done: Int, total: Int) {
    val c = RcTheme.colors
    val density = LocalDensity.current
    var numberTop by remember { mutableFloatStateOf(Float.NaN) }
    var numberHeight by remember { mutableFloatStateOf(0f) }
    val numberDp = if (numberHeight == 0f) 80.dp else with(density) { numberHeight.toDp() }
    val mid = if (numberTop.isNaN()) DEFAULT_NUMBER_MID else with(density) { (numberTop + numberHeight / 2f).toDp() }
    val light = maxOf(LIGHT_MIN, (numberDp / 2 + LIGHT_REACH) / LIGHT_RADIUS_SHARE)
    Box(Modifier.fillMaxWidth().heightIn(min = STAGE_MIN)) {
        Stage(
            prepare = NoPet,
            count = 0,
            limit = 1,
            dead = false,
            description = "",
            petY = mid - light * LIGHT_DROP_SHARE,
            petSize = light,
            modifier = Modifier.matchParentSize().clearAndSetSemantics {},
        )
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                stringResource(R.string.waiting_the_stage_is_ready_the),
                style = MaterialTheme.typography.bodyMedium,
                color = c.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 18.dp, start = RcDimens.ScreenPadding, end = RcDimens.ScreenPadding),
            )
            Spacer(Modifier.height(LINE_TO_NUMBER))
            // One node for TalkBack. It isn't a live region: the figure changes with every frame, and the status line is the one that speaks.
            Column(
                Modifier
                    .onPlaced { numberTop = it.positionInParent().y }
                    .semantics(mergeDescendants = true) {
                        contentDescription = if (done == 0) str(R.string.waiting_planning_the_scene_first) else str(R.string.waiting_of_frames_drawn, done, total)
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                RollingNumber(
                    done,
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 80.sp,
                        lineHeight = 80.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-3).sp,
                        fontFeatureSettings = "tnum",
                    ),
                    color = c.textPrimary,
                    modifier = Modifier.onSizeChanged { numberHeight = it.height.toFloat() },
                )
                Spacer(Modifier.height(NUMBER_TO_OF))
                Text(
                    if (done == 0) stringResource(R.string.waiting_planning_the_scene_first_2) else stringResource(R.string.waiting_of_frames_drawn_2, total),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = c.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = RcDimens.ScreenPadding),
                )
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

private enum class StepState { DONE, NOW, NEXT }

// Where the job is, by name (owner's pick, 2026-11-10): planning, drawing (its count rolls), then on its way to the
// phone. Done steps are ticked, the current one spins. Made: one Confirm tick.
@Composable
private fun JobSteps(done: Int, total: Int, arriving: MakePhase.Arriving?) {
    val c = RcTheme.colors
    val haptics = LocalHapticFeedback.current
    val made = arriving != null && !arriving.failed
    LaunchedEffect(made) { if (made) haptics.performHapticFeedback(HapticFeedbackType.Confirm) }
    val drawn = arriving != null || (total > 0 && done >= total)
    val plan = if (done > 0 || drawn) StepState.DONE else StepState.NOW
    val draw = when {
        drawn -> StepState.DONE
        done > 0 -> StepState.NOW
        else -> StepState.NEXT
    }
    val pack = when {
        arriving?.failed == true -> StepState.NEXT
        drawn -> StepState.NOW
        else -> StepState.NEXT
    }
    val body = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(c.card)
            .rcEdge(c, RoundedCornerShape(18.dp))
            .clearAndSetSemantics { }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        StepRow(plan) { Text(stringResource(R.string.waiting_step_plan), style = body, color = stepInk(plan)) }
        StepRow(draw) {
            Text(stringResource(R.string.waiting_step_draw), style = body, color = stepInk(draw))
            if (total > 0) {
                Text(" · ", style = body, color = c.textSecondary)
                RollingNumber(done.coerceAtMost(total), style = body, color = stepInk(draw))
                Text(stringResource(R.string.waiting_step_of, total), style = body, color = stepInk(draw))
            }
        }
        StepRow(pack) { Text(stringResource(R.string.waiting_step_pack), style = body, color = stepInk(pack)) }
    }
}

@Composable
private fun stepInk(state: StepState): Color = if (state == StepState.NEXT) RcTheme.colors.textSecondary else RcTheme.colors.textPrimary

@Composable
private fun StepRow(state: StepState, text: @Composable () -> Unit) {
    val c = RcTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            Crossfade(state, animationSpec = tween(200), label = "step") { s ->
                when (s) {
                    StepState.DONE -> RcCheckBadge(size = 20.dp)
                    StepState.NOW -> CircularProgressIndicator(Modifier.size(16.dp), color = c.textPrimary, trackColor = c.textTertiary, strokeWidth = 2.dp)
                    StepState.NEXT -> Box(Modifier.size(16.dp).border(1.5.dp, c.textTertiary, CircleShape))
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) { text() }
    }
}

// What is under the bar: the wait, or what happens once the job is done
@Composable
private fun Status(arriving: MakePhase.Arriving?, waitLine: String, onRetryFetch: () -> Unit) {
    val c = RcTheme.colors
    Column(
        Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (arriving?.failed == true) {
            // Made, paid for and waiting on the server: only the trip to the phone failed
            ProblemLine(
                stringResource(R.string.waiting_scene_didn_t_reach),
                action = stringResource(R.string.problem_try_again),
                onAction = onRetryFetch,
                boxed = true,
            )
        } else {
            Text(
                if (arriving == null) waitLine else stringResource(R.string.waiting_almost_there),
                style = MaterialTheme.typography.bodyMedium,
                color = c.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun BriefCard(words: String, briefLine: String, photo: ImageBitmap?) {
    val c = RcTheme.colors
    RcCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (photo != null) {
                Image(
                    BitmapPainter(photo),
                    contentDescription = stringResource(R.string.our_ai_tab_your_photo),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)),
                )
            }
            Column(Modifier.weight(1f)) {
                if (words.isNotBlank()) {
                    Text(
                        "“${words.trim()}”",
                        style = MaterialTheme.typography.titleSmall,
                        color = c.textPrimary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                }
                Text(
                    briefLine,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = c.textSecondary,
                )
            }
        }
    }
}

@Composable
internal fun BackButton(onBack: () -> Unit) {
    // 44 dp to look at; minimumInteractiveComponentSize makes the touch target 48 dp
    RcIconButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back), onBack, Modifier.minimumInteractiveComponentSize())
}

private fun notificationsAllowed(context: Context): Boolean =
    Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

// Where the user is told they will hear, or asked to allow it. Granted state is read again on every resume,
// since the settings page this opens can change it.
@Composable
private fun NotifyFooter() {
    val c = RcTheme.colors
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(notificationsAllowed(context)) }
    var refused by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        allowed = notificationsAllowed(context)
        onPauseOrDispose {}
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        allowed = ok
        if (!ok) refused = true
    }
    NightFooter {
        if (allowed) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Notifications, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.waiting_we_ll_tell_you_when), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            }
        } else if (refused) {
            RcAccentButton(
                stringResource(R.string.waiting_turn_on_notifications),
                {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                },
                Modifier.fillMaxWidth(),
                icon = Icons.Rounded.Notifications,
                maxLines = 2,
            )
        } else {
            RcAccentButton(
                stringResource(R.string.waiting_notify_me_when_it_s),
                { if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) },
                Modifier.fillMaxWidth(),
                icon = Icons.Rounded.Notifications,
                maxLines = 2,
            )
        }
    }
}

private fun previewJob(done: Int, total: Int = 20) = SceneJob(
    id = "job", status = "running", description = "a plump hamster", style = "cartoon", frames = total, hasPhoto = false,
    framesDone = done, framesTotal = total, revision = 0, packPath = null, error = null, refunded = false,
    createdAtMillis = 0, redo = null,
)

private val WORDS: String get() = str(R.string.waiting_a_hamster_on_a_tiny)
private val BRIEF: String get() = str(R.string.waiting_cartoon_20_frames_3_credits)
private val WAIT: String get() = str(R.string.waiting_usually_4_to_6_minutes)

@Composable
private fun PreviewWaiting(dark: Boolean, job: SceneJob?, arriving: MakePhase.Arriving? = null, photo: Boolean = false) =
    DoomPetTheme(darkTheme = dark) {
        WaitingScreen(
            job, arriving, WORDS, BRIEF,
            if (photo) ImageBitmap.imageResource(R.drawable.style_cartoon) else null,
            WAIT, onRetryFetch = {}, onBack = {},
        )
    }

@Preview(name = "Frame 0, light", widthDp = 390, heightDp = 844)
@Composable
private fun Frame0Light() = PreviewWaiting(false, previewJob(0))

@Preview(name = "Frame 0, dark", widthDp = 390, heightDp = 844)
@Composable
private fun Frame0Dark() = PreviewWaiting(true, previewJob(0))

@Preview(name = "12 of 20, light", widthDp = 390, heightDp = 844)
@Composable
private fun TwelveOfTwentyLight() = PreviewWaiting(false, previewJob(12), photo = true)

@Preview(name = "12 of 20, dark", widthDp = 390, heightDp = 844)
@Composable
private fun TwelveOfTwentyDark() = PreviewWaiting(true, previewJob(12), photo = true)

@Preview(name = "Arriving, light", widthDp = 390, heightDp = 844)
@Composable
private fun ArrivingLight() = PreviewWaiting(false, previewJob(20).copy(status = "done"), MakePhase.Arriving(failed = false))

@Preview(name = "Arriving, dark", widthDp = 390, heightDp = 844)
@Composable
private fun ArrivingDark() = PreviewWaiting(true, previewJob(20).copy(status = "done"), MakePhase.Arriving(failed = false))

@Preview(name = "Fetch failed, light", widthDp = 390, heightDp = 844)
@Composable
private fun FetchFailedLight() = PreviewWaiting(false, previewJob(20).copy(status = "done"), MakePhase.Arriving(failed = true))

@Preview(name = "Fetch failed, dark", widthDp = 390, heightDp = 844)
@Composable
private fun FetchFailedDark() = PreviewWaiting(true, previewJob(20).copy(status = "done"), MakePhase.Arriving(failed = true))

@Preview(name = "12 of 20, font 2.0, light", widthDp = 360, heightDp = 640, fontScale = 2f)
@Composable
private fun TwelveOfTwentyBigFontLight() = PreviewWaiting(false, previewJob(12), photo = true)

@Preview(name = "Fetch failed, font 1.3, dark", widthDp = 360, heightDp = 640, fontScale = 1.3f)
@Composable
private fun FetchFailedBigFontDark() = PreviewWaiting(true, previewJob(20).copy(status = "done"), MakePhase.Arriving(failed = true))
