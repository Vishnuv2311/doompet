package dev.vishnuv.realitycheck.ui.builder

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.cloud.YOUR_AI_FRAME_STOPS
import dev.vishnuv.realitycheck.pack.SceneText
import dev.vishnuv.realitycheck.ui.components.FrameTile
import dev.vishnuv.realitycheck.ui.components.RcAccentButton
import dev.vishnuv.realitycheck.ui.components.RcChoiceChip
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcProgressBar
import dev.vishnuv.realitycheck.ui.components.RcSecondaryButton
import dev.vishnuv.realitycheck.ui.components.RcTextAction
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import java.io.File
import kotlinx.coroutines.launch

// A scene made with the user's own AI, as five numbered steps: the first one not done is open, and a tap opens
// any other. Every picture is on screen, in the order it will play, before anything is saved.
@Composable
fun YourAiTab(onDone: (String?) -> Unit, onImport: () -> Unit, onSceneKit: () -> Unit, model: YourAiViewModel = hiltViewModel()) {
    val state by model.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var previewing by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PICK)) { uris ->
        if (uris.isNotEmpty()) model.addImages(uris)
    }
    val steps = remember(state) { yourAiSteps(state) }

    YourAiSteps(
        state = state,
        steps = steps,
        wanted = state.wanted,
        actions = StepActions(
            setDescription = model::setDescription,
            setStyle = model::setStyle,
            setFrames = model::setFrames,
            copy = {
                scope.launch {
                    copyPrompt(context, model.prompt())
                    Toast.makeText(context, "Prompt copied", Toast.LENGTH_SHORT).show()
                    model.markCopied()
                }
            },
            setPasted = model::setPasted,
            pasteText = {
                val text = clipboardText(context)
                if (text == null) Toast.makeText(context, "No text on the clipboard", Toast.LENGTH_SHORT).show()
                else model.setPasted(text)
            },
            pickImages = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            pasteImage = {
                val uri = clipboardImage(context)
                if (uri == null) Toast.makeText(context, "No image on the clipboard", Toast.LENGTH_SHORT).show()
                else model.addImages(listOf(uri))
            },
            tap = model::tap,
            remove = model::removeSelected,
            preview = { previewing = true },
            save = { model.save { onDone(it) } },
            import = onImport,
            sceneKit = onSceneKit,
        ),
    )
    if (previewing) ScenePreviewDialog(prepare = model::preview, onDismiss = { previewing = false })
}

private class StepActions(
    val setDescription: (String) -> Unit,
    val setStyle: (KitStyle) -> Unit,
    val setFrames: (Int) -> Unit,
    val copy: () -> Unit,
    val setPasted: (String) -> Unit,
    val pasteText: () -> Unit,
    val pickImages: () -> Unit,
    val pasteImage: () -> Unit,
    val tap: (File) -> Unit,
    val remove: () -> Unit,
    val preview: () -> Unit,
    val save: () -> Unit,
    val import: () -> Unit,
    val sceneKit: () -> Unit,
)

@Composable
private fun YourAiSteps(state: YourAiState, steps: List<YourAiStep>, wanted: Int?, actions: StepActions) {
    val c = RcTheme.colors
    // The steps the user tapped open, one bit each. Saved, so a turn of the phone keeps them.
    var tappedOpen by rememberSaveable { mutableIntStateOf(0) }
    val saveOpen = steps[4].mark == StepMark.NOW || tappedOpen and (1 shl 4) != 0

    Column {
        // The other way: the whole scene made on a computer. On top, so it's seen before the steps.
        KitCard(actions.sceneKit)
        Spacer(Modifier.size(16.dp))
        Text(
            "Free. Your AI draws the pictures, DoomPet turns them into a scene.",
            style = MaterialTheme.typography.bodyMedium,
            color = c.textSecondary,
        )
        Spacer(Modifier.size(20.dp))
        steps.forEachIndexed { i, step ->
            val now = step.mark == StepMark.NOW
            val open = now || tappedOpen and (1 shl i) != 0
            StepRow(
                step = step,
                last = i == steps.lastIndex,
                open = open,
                onToggle = if (now) null else ({ tappedOpen = tappedOpen xor (1 shl i) }),
            ) {
                // Only the NOW step's button is orange
                when (i) {
                    0 -> DescribeBody(state, actions)
                    1 -> CopyBody(state, now, actions)
                    2 -> PasteBody(state, actions)
                    3 -> PicturesBody(state, wanted, now, actions)
                    else -> CheckBody(state, now, actions)
                }
            }
        }
        if (!saveOpen) state.error?.let { ErrorLine(it, Modifier.padding(top = 4.dp)) }
        Spacer(Modifier.size(4.dp))
        RcTextAction("Or import a .doompet file", actions.import)
    }
}

// One step: the circle and title, then what it says it did and, when open, what to do. A 2 dp line joins the circles.
@Composable
private fun StepRow(
    step: YourAiStep,
    last: Boolean,
    open: Boolean,
    onToggle: (() -> Unit)?,
    body: @Composable ColumnScope.() -> Unit,
) {
    val c = RcTheme.colors
    val line = c.border
    val mark = when (step.mark) {
        StepMark.DONE -> "done"
        StepMark.NOW -> "next"
        StepMark.LATER -> "later"
    }
    Column(
        Modifier.fillMaxWidth().drawBehind {
            if (!last) drawRect(line, Offset(13.dp.toPx(), 42.dp.toPx()), Size(2.dp.toPx(), size.height - 44.dp.toPx()))
        },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .then(if (onToggle != null) Modifier.clickable(role = Role.Button, onClick = onToggle) else Modifier)
                .clearAndSetSemantics {
                    contentDescription = "Step ${step.number}, ${step.title}"
                    stateDescription = mark + if (onToggle != null) (if (open) ", open" else ", closed") else ""
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StepCircle(step)
            Spacer(Modifier.width(14.dp))
            Text(
                step.title,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold),
                color = if (step.mark == StepMark.LATER) c.textSecondary else c.textPrimary,
            )
        }
        Column(Modifier.padding(start = 42.dp, bottom = 14.dp)) {
            step.summary?.let {
                Text(it, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp), color = c.textSecondary)
            }
            if (open) {
                Spacer(Modifier.size(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = body)
            }
        }
    }
}

// Done: an ink fill with a check. Now: a 2 dp ring with the number. Later: a lighter 1.5 dp ring.
@Composable
private fun StepCircle(step: YourAiStep) {
    val c = RcTheme.colors
    val base = Modifier.size(28.dp).clip(CircleShape)
    when (step.mark) {
        StepMark.DONE -> Box(base.background(c.ink), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = c.onInk, modifier = Modifier.size(16.dp))
        }
        StepMark.NOW -> Box(base.border(2.dp, c.textPrimary, CircleShape), contentAlignment = Alignment.Center) {
            StepNumber(step.number, c.textPrimary)
        }
        StepMark.LATER -> Box(base.border(1.5.dp, c.textTertiary, CircleShape), contentAlignment = Alignment.Center) {
            StepNumber(step.number, c.textSecondary)
        }
    }
}

@Composable
private fun StepNumber(n: Int, color: Color) {
    Text(
        n.toString(),
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
        color = color,
    )
}

@Composable
private fun DescribeBody(state: YourAiState, actions: StepActions) {
    StepField(
        label = "What gets hit, and with what?",
        value = state.description,
        onChange = actions.setDescription,
        placeholder = "my red car, people throw stones at it",
        minLines = 2,
    )
    FieldLabel("Style")
    StyleTiles(state.style, actions.setStyle)
    FieldLabel("Frames")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        YOUR_AI_FRAME_STOPS.forEach { frames ->
            RcChoiceChip("$frames", state.frames == frames, { actions.setFrames(frames) }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun CopyBody(state: YourAiState, now: Boolean, actions: StepActions) {
    ActionButton("Copy the prompt", actions.copy, now, Modifier.fillMaxWidth(), enabled = state.description.isNotBlank())
    Text(
        "Paste it into ChatGPT, Gemini or any AI that draws.",
        style = MaterialTheme.typography.bodySmall,
        color = RcTheme.colors.textSecondary,
    )
}

@Composable
private fun PasteBody(state: YourAiState, actions: StepActions) {
    StepField(label = "Paste what your AI wrote", value = state.pasted, onChange = actions.setPasted, maxLines = 6)
    (state.text as? SceneText.Bad)?.let { ErrorLine(it.problems.joinToString("\n")) }
    RcSecondaryButton("Paste", actions.pasteText, Modifier.fillMaxWidth())
}

@Composable
private fun PicturesBody(state: YourAiState, wanted: Int?, now: Boolean, actions: StepActions) {
    val c = RcTheme.colors
    Text(
        "In the order your AI made them. Tap two to swap them.",
        style = MaterialTheme.typography.bodySmall,
        color = c.textSecondary,
    )
    val slots = maxOf(state.images.size, wanted ?: 0)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        (0 until slots).chunked(GRID_COLUMNS).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { i ->
                    val file = state.images.getOrNull(i)
                    FrameTile(
                        image = file?.let { state.thumbs[it] },
                        description = if (file == null) "Empty slot ${i + 1}" else "Picture ${i + 1}",
                        modifier = Modifier.weight(1f),
                        number = i + 1,
                        selected = file != null && file == state.selected,
                        onClick = file?.let { f -> { actions.tap(f) } },
                    )
                }
                repeat(GRID_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    if (state.selected != null) RcTextAction("Remove", actions.remove)
    val (count, left) = pictureCount(state.images.size, wanted)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
        Text(
            count,
            style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
            color = c.textPrimary,
        )
        if (left != null) {
            Text(
                left,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = if (wanted != null && state.images.size > wanted) c.danger else c.textSecondary,
            )
        }
    }
    RcProgressBar(if (wanted == null || wanted == 0) 0f else state.images.size.toFloat() / wanted)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ActionButton("From gallery", actions.pickImages, now, Modifier.weight(3f))
        RcSecondaryButton("Paste", actions.pasteImage, Modifier.weight(2f))
    }
}

@Composable
private fun CheckBody(state: YourAiState, now: Boolean, actions: StepActions) {
    Text(
        "Play it through, then save it to your scenes.",
        style = MaterialTheme.typography.bodySmall,
        color = RcTheme.colors.textSecondary,
    )
    RcSecondaryButton("Preview", actions.preview, Modifier.fillMaxWidth(), enabled = state.canSave)
    if (state.saving) SavingButton(now)
    else ActionButton("Save to my scenes", actions.save, now, Modifier.fillMaxWidth(), enabled = state.canSave)
    state.error?.let { ErrorLine(it) }
}

// Orange only on the NOW step, so there is one orange button on screen at a time
@Composable
private fun ActionButton(text: String, onClick: () -> Unit, accent: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true) {
    if (accent) RcAccentButton(text, onClick, modifier, enabled) else RcSecondaryButton(text, onClick, modifier, enabled)
}

@Composable
private fun SavingButton(accent: Boolean) {
    val c = RcTheme.colors
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = RcDimens.ButtonHeight)
            .clip(RoundedCornerShape(RcDimens.ButtonRadius))
            .background(if (accent) c.accent.copy(alpha = 0.4f) else c.card)
            .semantics { contentDescription = "Saving" },
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = if (accent) c.onAccent else c.textPrimary)
    }
}

@Composable
private fun ErrorLine(message: String, modifier: Modifier = Modifier) {
    Text(message, style = MaterialTheme.typography.bodySmall, color = RcTheme.colors.danger, modifier = modifier)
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

private fun clipboardText(context: Context): String? {
    val clip = context.getSystemService(ClipboardManager::class.java).primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()?.takeIf { it.isNotBlank() }
}

private const val GRID_COLUMNS = 5
// PickMultipleVisualMedia refuses more than the system's limit, which is 100 on some phones. More can be added after.
private const val MAX_PICK = 50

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

private val noActions = StepActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})

@Preview(name = "Your AI, step 1", widthDp = 360, heightDp = 1500)
@Composable
private fun StepOnePreview() = PreviewBoth {
    val state = YourAiState()
    YourAiSteps(state, yourAiSteps(state), wanted = null, actions = noActions)
}

@Preview(name = "Your AI, step 4, 14 of 20", widthDp = 360, heightDp = 1500)
@Composable
private fun StepFourPreview() = PreviewBoth {
    val art: ImageBitmap = ImageBitmap.imageResource(R.drawable.style_cartoon)
    val files = (0 until 14).map { File("p$it.png") }
    val state = YourAiState(
        description = "A clay vase. Arrows hit it, it shatters at the end.",
        style = KitStyle.CLAY,
        frames = 20,
        images = files,
        thumbs = files.associateWith { art },
        selected = files[6],
        copied = true,
    )
    // No scene text can be built here, so the steps are written out
    val steps = listOf(
        YourAiStep(1, "Describe it", "“A clay vase. Arrows hit it, it shatters at the end.” · 3D clay · 20 frames", StepMark.DONE),
        YourAiStep(2, "Copy the prompt, open your AI", "Copied. Paste it into ChatGPT, Gemini or any AI that draws.", StepMark.DONE),
        YourAiStep(3, "Paste what it wrote", "Read it: 20 frames, 5 stages.", StepMark.DONE),
        YourAiStep(4, "Add its pictures", null, StepMark.NOW),
        YourAiStep(5, "Check the order", null, StepMark.LATER),
    )
    YourAiSteps(state, steps, wanted = 20, actions = noActions)
}
