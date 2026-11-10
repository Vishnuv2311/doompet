package dev.vishnuv.realitycheck.ui.about

import android.Manifest
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.feedback.ChatMessage
import dev.vishnuv.realitycheck.feedback.Delivery
import dev.vishnuv.realitycheck.feedback.FeedbackChat
import dev.vishnuv.realitycheck.feedback.FeedbackKind
import dev.vishnuv.realitycheck.feedback.FeedbackProblem
import dev.vishnuv.realitycheck.feedback.MAX_FEEDBACK_CHARS
import dev.vishnuv.realitycheck.feedback.canSend
import dev.vishnuv.realitycheck.feedback.showKinds
import dev.vishnuv.realitycheck.notes.PetNotes
import dev.vishnuv.realitycheck.notes.ReplyNotes
import dev.vishnuv.realitycheck.ui.components.RcConfirmDialog
import dev.vishnuv.realitycheck.ui.components.ProblemLine
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcIconButton
import dev.vishnuv.realitycheck.ui.components.RcTopBar
import dev.vishnuv.realitycheck.ui.components.rcContentWidth
import dev.vishnuv.realitycheck.ui.components.rememberMotionOn
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

// Talk to DoomPet: one chat per install. Its motion plays once (spec "Motion"): the sent bubble springs up (360 ms),
// "Sent ✓" fades in (300 ms), the local line rises 400 ms later, and a new reply shows three dots bouncing three
// times (1.5 s) before its bubble. With animations off everything just appears.

private const val SEND_MS = 360
private const val TICK_MS = 300
private const val GOT_IT_DELAY_MS = 400L
private const val DOTS_MS = 1500

@Composable
fun TalkScreen(onBack: () -> Unit, modifier: Modifier = Modifier, model: TalkViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val chat by model.chat.collectAsStateWithLifecycle()
    val problem by model.problem.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    // Once a message has gone through, the first time only: ask where Android needs asking. A refusal changes nothing.
    // Derived from the chat here, so a send that ends after this screen is gone touches no launcher.
    val ask = shouldAskNotifications(chat, Build.VERSION.SDK_INT, PetNotes.allowed(context))
    LaunchedEffect(ask) {
        if (ask) {
            model.markAskedNotifications()
            if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    LaunchedEffect(Unit) {
        ReplyNotes.clear(context)
        model.open()
    }
    TalkContent(
        chat = chat,
        problem = problem,
        onBack = onBack,
        onSend = { text, kind -> model.send(text, kind) },
        onRetry = { id -> model.retry(id) },
        onSeen = {
            model.markSeen()
            ReplyNotes.clear(context)
        },
        onDelete = { confirmDelete = true },
        onDeleteRetry = { confirmDelete = true },
        modifier = modifier,
    )
    if (confirmDelete) {
        RcConfirmDialog(
            title = stringResource(R.string.about_delete_title),
            text = stringResource(R.string.about_delete_text),
            keepText = stringResource(R.string.import_dialogs_cancel),
            goText = stringResource(R.string.about_delete_confirm),
            onKeep = { confirmDelete = false },
            onGo = {
                confirmDelete = false
                scope.launch { if (model.delete()) onBack() }
            },
        )
    }
}

@Composable
internal fun TalkContent(
    chat: FeedbackChat,
    problem: FeedbackProblem?,
    onBack: () -> Unit,
    onSend: (String, FeedbackKind?) -> Unit,
    onRetry: (String) -> Unit,
    onSeen: () -> Unit,
    onDelete: () -> Unit,
    onDeleteRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = RcTheme.colors
    val context = LocalContext.current
    val motion = rememberMotionOn()
    var text by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf<String?>(null) }
    // Set on a tap on send; the words go once the bubble exists, never before
    var awaiting by remember { mutableStateOf(false) }
    val count = chat.messages.size
    LaunchedEffect(count) {
        if (awaiting) {
            text = ""
            kind = null
            awaiting = false
        }
    }
    val icon = remember {
        runCatching { context.packageManager.getApplicationIcon(context.packageName).toBitmap(96, 96).asImageBitmap() }.getOrNull()
    }
    // Bubbles here when the screen opened sit still; later ones spring in
    val opening = remember { chat.messages.mapTo(HashSet()) { it.id } }

    // A new reply: dots in place of it (and any after it) for 1.5 s, then the bubble, then it counts as seen
    val replyId = dotsFor(chat)
    var typing by remember { mutableStateOf(false) }
    LaunchedEffect(replyId) {
        if (replyId == null) return@LaunchedEffect
        if (motion) {
            typing = true
            delay(DOTS_MS.toLong())
            typing = false
        }
        onSeen()
    }
    val hiddenFrom = if (typing) chat.messages.indexOfFirst { it.id == replyId } else -1
    val shown = if (hiddenFrom >= 0) chat.messages.subList(0, hiddenFrom) else chat.messages

    // The local line comes 400 ms after "Sent ✓"; one already there when the chat opens just sits
    val gotIt = remember { MutableTransitionState(showGotIt(chat)) }
    val gotItNow = showGotIt(chat) && !typing
    LaunchedEffect(gotItNow) {
        if (gotItNow && !gotIt.currentState && motion) delay(GOT_IT_DELAY_MS)
        gotIt.targetState = gotItNow
    }

    // Keep the newest in view: after a send, a reply, the dots, and when the keyboard moves the box
    val list = rememberLazyListState()
    val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
    val lastMine = shown.lastOrNull { it.mine }?.id
    val rows = 1 + shown.size + (if (typing) 1 else 0) + (if (gotIt.targetState || gotIt.currentState) 1 else 0)
    LaunchedEffect(rows, imeBottom, gotItNow) {
        if (rows > 0) list.animateScrollToItem(rows - 1)
    }

    Column(
        modifier
            .background(c.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
            .navigationBarsPadding()
            .imePadding()
            .rcContentWidth(),
    ) {
        var menu by remember { mutableStateOf(false) }
        RcTopBar(
            title = stringResource(R.string.about_talk),
            navigation = { RcIconButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back), onClick = onBack) },
            action = if (chat.messages.isEmpty()) null else ({
                Box {
                    RcIconButton(Icons.Rounded.MoreVert, stringResource(R.string.limit_more), onClick = { menu = true })
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = c.sheet) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.about_delete), color = c.danger) },
                            onClick = { menu = false; onDelete() },
                        )
                    }
                }
            }),
        )
        LazyColumn(
            state = list,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = RcDimens.ScreenPadding, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "greeting") { Theirs(stringResource(R.string.about_greeting), icon, time = null) }
            items(shown.size, key = { shown[it].id }) { i ->
                val m = shown[i]
                if (m.mine) {
                    Mine(
                        m, tick = m.id == lastMine && m.delivery == Delivery.SENT,
                        springs = motion && m.id !in opening,
                        canRetry = offerTryAgain(problem),
                        onRetry = { onRetry(m.id) },
                    )
                } else {
                    Theirs(m.text, icon, time = DateFormat.getTimeFormat(context).format(m.at), springs = motion && m.id !in opening)
                }
            }
            if (typing) item(key = "typing") { Typing(icon) }
            if (gotIt.targetState || gotIt.currentState) item(key = "gotit") {
                AnimatedVisibility(
                    visibleState = gotIt,
                    enter = if (motion) fadeIn(tween(TICK_MS)) + slideInVertically(tween(TICK_MS)) { it / 3 } else androidx.compose.animation.EnterTransition.None,
                ) { Theirs(stringResource(R.string.about_got_it), icon, time = null) }
            }
        }
        Column(Modifier.padding(horizontal = RcDimens.ScreenPadding).padding(bottom = 10.dp)) {
            val limit = problem == FeedbackProblem.LIMIT
            ProblemLine(text = if (limit) stringResource(R.string.about_limit) else null)
            ProblemLine(
                text = if (problem == FeedbackProblem.DELETE_FAILED) stringResource(R.string.about_delete_failed) else null,
                action = stringResource(R.string.about_try_again),
                onAction = onDeleteRetry,
            )
            if (chat.showKinds()) {
                Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip(stringResource(R.string.about_kind_bug), kind == FeedbackKind.BUG.name) { kind = if (kind == FeedbackKind.BUG.name) null else FeedbackKind.BUG.name }
                    Chip(stringResource(R.string.about_kind_idea), kind == FeedbackKind.IDEA.name) { kind = if (kind == FeedbackKind.IDEA.name) null else FeedbackKind.IDEA.name }
                }
            }
            Composer(
                text = text,
                hint = stringResource(boxHint(chat)),
                onText = { if (it.length <= MAX_FEEDBACK_CHARS) text = it },
                canSend = canSend(text) && !awaiting,
                onSend = {
                    awaiting = true
                    onSend(text, kind?.let { FeedbackKind.valueOf(it) })
                },
            )
            if (chat.messages.isEmpty()) {
                Text(
                    stringResource(R.string.about_sent_with),
                    style = MaterialTheme.typography.labelMedium,
                    color = c.textSecondary,
                    modifier = Modifier.padding(top = 8.dp, start = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun Composer(text: String, hint: String, onText: (String) -> Unit, canSend: Boolean, onSend: () -> Unit) {
    val c = RcTheme.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.card).padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f).padding(vertical = 6.dp)) {
            if (text.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyLarge, color = c.textSecondary)
            BasicTextField(
                value = text,
                onValueChange = onText,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.textPrimary),
                cursorBrush = SolidColor(c.accent),
                maxLines = 6,
                modifier = Modifier.fillMaxWidth().heightIn(min = 24.dp),
            )
        }
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (canSend) c.accent else c.cardRaised)
                .clickable(enabled = canSend, role = Role.Button, onClick = onSend),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.Send, stringResource(R.string.submit_send),
                tint = if (canSend) c.onAccent else c.textTertiary, modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun Chip(label: String, on: Boolean, onClick: () -> Unit) {
    val c = RcTheme.colors
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        color = if (on) c.onSelected else c.textPrimary,
        modifier = Modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(if (on) c.selected else c.card)
            .clickable(role = Role.Checkbox, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

// A bubble springs up from the box, once
@Composable
private fun rememberSpring(on: Boolean): Float {
    val p = remember { Animatable(if (on) 0f else 1f) }
    LaunchedEffect(Unit) { if (on) p.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow)) }
    return p.value
}

@Composable
private fun Mine(m: ChatMessage, tick: Boolean, springs: Boolean, canRetry: Boolean, onRetry: () -> Unit) {
    val c = RcTheme.colors
    val p = rememberSpring(springs)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        Text(
            m.text,
            style = MaterialTheme.typography.bodyMedium,
            color = c.onInk,
            modifier = Modifier
                .graphicsLayer {
                    translationY = (1f - p) * 40.dp.toPx()
                    alpha = p.coerceIn(0f, 1f)
                }
                .widthIn(max = 280.dp)
                .clip(RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp))
                .background(c.ink)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        )
        if (m.delivery == Delivery.NOT_SENT) {
            if (canRetry) {
                ProblemLine(text = stringResource(R.string.about_not_sent), action = stringResource(R.string.about_try_again), onAction = onRetry)
            } else {
                ProblemLine(text = stringResource(R.string.about_not_sent))
            }
        }
        // "Sent ✓" fades in over 300 ms when the tick first shows
        val shownTick = remember { MutableTransitionState(!springs) }
        shownTick.targetState = tick
        AnimatedVisibility(visibleState = shownTick, enter = fadeIn(tween(TICK_MS))) {
            Text(
                stringResource(R.string.about_sent),
                style = MaterialTheme.typography.labelMedium,
                color = c.textSecondary,
                modifier = Modifier.padding(top = 4.dp, end = 4.dp),
            )
        }
    }
}

@Composable
private fun Theirs(text: String, icon: androidx.compose.ui.graphics.ImageBitmap?, time: String?, springs: Boolean = false) {
    val c = RcTheme.colors
    val p = rememberSpring(springs)
    Row(
        Modifier.fillMaxWidth().graphicsLayer {
            translationY = (1f - p) * 12.dp.toPx()
            alpha = p.coerceIn(0f, 1f)
        },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Avatar(icon)
        Column(
            Modifier
                .widthIn(max = 280.dp)
                .clip(RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp))
                .background(c.card)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(text, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
            if (time != null) Text(time, style = MaterialTheme.typography.labelSmall, color = c.textSecondary, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun Avatar(icon: androidx.compose.ui.graphics.ImageBitmap?) {
    Box(Modifier.size(28.dp).clip(CircleShape).background(RcTheme.colors.card)) {
        if (icon != null) Image(icon, contentDescription = null, modifier = Modifier.fillMaxSize())
    }
}

// Three dots, each bouncing three times over 1.5 s, then the bubble takes their place
@Composable
private fun Typing(icon: androidx.compose.ui.graphics.ImageBitmap?) {
    val c = RcTheme.colors
    val clock = remember { Animatable(0f) }
    LaunchedEffect(Unit) { clock.animateTo(1f, tween(DOTS_MS, easing = LinearEasing)) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        Avatar(icon)
        Row(
            Modifier.clip(RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp)).background(c.card).padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            repeat(3) { dot ->
                Box(
                    Modifier
                        .offset { androidx.compose.ui.unit.IntOffset(0, (-4.dp.toPx() * bounce(clock.value, dot)).toInt()) }
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(c.textSecondary),
                )
            }
        }
    }
}

// Three bounces across the clock; each dot starts a little after the one before
private fun bounce(t: Float, dot: Int): Float {
    val x = (t * 3f - dot * 0.12f) % 1f
    return if (t * 3f - dot * 0.12f < 0f) 0f else sin(PI.toFloat() * x.coerceIn(0f, 1f))
}

private val sample = FeedbackChat(
    threadId = "t", secret = "s",
    messages = listOf(
        ChatMessage("a", "The pet doesn't show on Reels.", mine = true, at = 1_700_000_000_000, delivery = Delivery.SENT),
        ChatMessage("b", "Thank you! Found it, a fix is coming.", mine = false, at = 1_700_000_100_000),
    ),
)

@Composable
private fun Preview(chat: FeedbackChat, dark: Boolean) = DoomPetTheme(darkTheme = dark) {
    TalkContent(chat, null, {}, { _, _ -> }, {}, {}, {}, {}, Modifier.fillMaxSize())
}

@Preview(name = "Empty light", widthDp = 360, heightDp = 700)
@Composable
private fun EmptyLight() = Preview(FeedbackChat(), dark = false)

@Preview(name = "Empty dark", widthDp = 360, heightDp = 700)
@Composable
private fun EmptyDark() = Preview(FeedbackChat(), dark = true)

@Preview(name = "Reply light", widthDp = 360, heightDp = 700)
@Composable
private fun ReplyLight() = Preview(sample, dark = false)

@Preview(name = "Reply dark", widthDp = 360, heightDp = 700)
@Composable
private fun ReplyDark() = Preview(sample, dark = true)
