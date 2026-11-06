package dev.vishnuv.realitycheck.ui.builder

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import dev.vishnuv.realitycheck.ui.components.NightFooter
import dev.vishnuv.realitycheck.ui.components.RcAccentButton
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcSecondaryButton
import dev.vishnuv.realitycheck.ui.components.RcSegmented
import dev.vishnuv.realitycheck.ui.components.RcTextAction
import dev.vishnuv.realitycheck.ui.components.RcTopBar
import dev.vishnuv.realitycheck.ui.theme.RcTheme

// Making a scene on a computer with the Scene Kit (option C of .agent/scene-kit-guide, "The replay"): the trip
// plays once with a real scene, then the user sends themselves one line through Android's share sheet and
// imports the file it makes. The phone can't see the computer, so nothing here tracks it. The words, style and
// frame count are Your AI's, so the two stay the same.
@Composable
fun SceneKitScreen(onBack: () -> Unit, onImport: () -> Unit, model: YourAiViewModel = hiltViewModel()) {
    val state by model.state.collectAsState()
    val context = LocalContext.current
    var tool by rememberSaveable { mutableStateOf(KitTool.CLAUDE) }
    var short by rememberSaveable { mutableStateOf(false) }
    val replay = rememberKitReplay()
    val ask = kitAsk(state.description, state.style, state.frames)
    val line = kitLine(tool, ask, short)
    val c = RcTheme.colors

    Column(
        Modifier
            .fillMaxSize()
            .background(c.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        RcTopBar(title = "On a computer", navigation = { BackButton(onBack) })
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = RcDimens.ScreenPadding),
        ) {
            Text(
                "Free. Claude Code or Codex makes the whole scene on your computer. You bring back one file.",
                style = MaterialTheme.typography.bodyMedium,
                color = c.textSecondary,
            )
            Spacer(Modifier.size(14.dp))
            KitReplay(replay, tool)
            Spacer(Modifier.size(10.dp))
            KIT_STEPS.forEachIndexed { i, (title, text) ->
                KitStepRow(i + 1, title, text, now = replay.part == i, onClick = { replay.playFrom(i) })
            }
            Spacer(Modifier.size(14.dp))
            RcSegmented(KitTool.entries.map { it.label }, selected = tool.ordinal, onSelect = { tool = KitTool.entries[it] })
            Spacer(Modifier.size(12.dp))
            StepField(
                label = "What gets hit, and with what?",
                value = state.description,
                onChange = model::setDescription,
                placeholder = "my red car, people throw stones at it",
                minLines = 2,
            )
            Spacer(Modifier.size(12.dp))
            LineCard(line, ask) {
                copyPrompt(context, line)
                Toast.makeText(context, "Line copied", Toast.LENGTH_SHORT).show()
            }
            RcTextAction(
                if (short) "First time? Use the full line" else "Done this before? Use the short line",
                { short = !short },
                Modifier.padding(top = 4.dp),
                color = c.textSecondary,
            )
            Spacer(Modifier.size(12.dp))
        }
        NightFooter {
            RcAccentButton(
                "Send to my computer",
                {
                    val send = Intent(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_SUBJECT, "Make a DoomPet scene")
                        .putExtra(Intent.EXTRA_TEXT, kitMessage(tool, line))
                    context.startActivity(Intent.createChooser(send, "Send to my computer"))
                },
                Modifier.fillMaxWidth(),
                icon = Icons.AutoMirrored.Rounded.Send,
            )
            Spacer(Modifier.size(8.dp))
            RcSecondaryButton("Import a scene", onImport, Modifier.fillMaxWidth(), icon = Icons.Rounded.Download)
        }
    }
}

private val KIT_STEPS = listOf(
    "Paste one line" to "In a terminal on your computer. It sets itself up.",
    "Your AI draws it" to "It asks a question or two, draws every frame and checks them.",
    "Bring back the file" to "Import it here and the next reel hits it.",
)

// A numbered part of the replay: the one playing is in ink, and a tap plays it again
@Composable
private fun KitStepRow(number: Int, title: String, text: String, now: Boolean, onClick: () -> Unit) {
    val c = RcTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = now }
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier.size(26.dp).clip(CircleShape).background(if (now) c.ink else c.card),
            contentAlignment = Alignment.Center,
        ) {
            Text("$number", style = MaterialTheme.typography.labelMedium, color = if (now) c.onInk else c.textSecondary)
        }
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = if (now) c.textPrimary else c.textSecondary)
            Text(text, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        }
    }
}

// The line, with the user's own request in full colour, and its Copy
@Composable
private fun LineCard(line: String, ask: String, onCopy: () -> Unit) {
    val c = RcTheme.colors
    val at = line.lastIndexOf(ask)
    val text = buildAnnotatedString {
        withStyle(SpanStyle(color = c.textSecondary)) { append(line.take(at.coerceAtLeast(0))) }
        withStyle(SpanStyle(color = c.textPrimary, fontWeight = FontWeight.SemiBold)) { append(if (at >= 0) ask else "") }
        withStyle(SpanStyle(color = c.textSecondary)) { append(if (at >= 0) line.substring(at + ask.length) else line) }
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.card).padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 6.dp),
    ) {
        Text(text, fontFamily = FontFamily.Monospace, fontSize = 12.5.sp, lineHeight = 19.sp, modifier = Modifier.padding(end = 8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            FieldLabel("Paste in a terminal")
            RcTextAction("Copy", onCopy, icon = Icons.Rounded.ContentCopy)
        }
    }
}
