package dev.vishnuv.realitycheck.ui.scenes

import dev.vishnuv.realitycheck.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.vishnuv.realitycheck.pack.PackLimits
import dev.vishnuv.realitycheck.pack.PackProblem
import dev.vishnuv.realitycheck.scene.frames.MAX_FRAMES
import dev.vishnuv.realitycheck.ui.PendingPack
import dev.vishnuv.realitycheck.ui.components.FrameTile
import dev.vishnuv.realitycheck.ui.components.ProblemIcon
import dev.vishnuv.realitycheck.ui.components.ProblemSheet
import dev.vishnuv.realitycheck.ui.components.RcPrimaryButton
import dev.vishnuv.realitycheck.ui.components.RcSecondaryButton
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import dev.vishnuv.realitycheck.util.Txt
import dev.vishnuv.realitycheck.util.text
import dev.vishnuv.realitycheck.util.txt

/** What a button on the "won't open" sheet does. */
internal enum class ImportStep { PICK_ANOTHER, UPDATE, CLOSE }

/** The sheet for a refused import: words for its [PackProblem], never the reader's reason. */
internal data class ImportCopy(
    val head: Txt,
    val text: Txt,
    val primary: Txt,
    val primaryStep: ImportStep,
    val secondary: Txt? = null,
    val secondaryStep: ImportStep? = null,
    val picture: Boolean = false,
)

internal fun importCopy(problem: PackProblem): ImportCopy {
    val pickAnother = txt(R.string.problem_pick_another)
    val ok = txt(R.string.problem_ok)
    return when (problem) {
        PackProblem.DAMAGED -> ImportCopy(
            txt(R.string.import_problem_wont_open), txt(R.string.import_problem_damaged),
            pickAnother, ImportStep.PICK_ANOTHER, ok, ImportStep.CLOSE,
        )
        PackProblem.PICTURE -> ImportCopy(
            txt(R.string.import_problem_wont_open), txt(R.string.import_problem_picture),
            pickAnother, ImportStep.PICK_ANOTHER, ok, ImportStep.CLOSE, picture = true,
        )
        PackProblem.TOO_BIG -> ImportCopy(
            txt(R.string.import_problem_too_big),
            txt(R.string.import_problem_too_big_line, MAX_FRAMES, PackLimits().maxSceneBytes / MIB),
            pickAnother, ImportStep.PICK_ANOTHER, ok, ImportStep.CLOSE,
        )
        PackProblem.PICTURE_TOO_BIG -> ImportCopy(
            txt(R.string.import_problem_too_big), txt(R.string.import_problem_picture_too_big),
            pickAnother, ImportStep.PICK_ANOTHER, ok, ImportStep.CLOSE, picture = true,
        )
        PackProblem.NEWER -> ImportCopy(
            txt(R.string.import_problem_newer), txt(R.string.import_problem_newer_line),
            txt(R.string.problem_update), ImportStep.UPDATE, txt(R.string.problem_not_now), ImportStep.CLOSE,
        )
        PackProblem.OLDER -> ImportCopy(
            txt(R.string.import_problem_older), txt(R.string.import_problem_older_line),
            ok, ImportStep.CLOSE,
        )
    }
}

private const val MIB = 1024 * 1024

// What an import leads to: the pack to confirm, or the sheet saying why a file won't open. The pack shows every
// image it holds before it is installed.
@Composable
internal fun ImportDialogs(
    pending: PendingPack?,
    problem: PackProblem?,
    onConfirmImport: (Boolean) -> Unit,
    onDismissProblem: () -> Unit,
    onPickAnother: () -> Unit,
    onUpdate: () -> Unit,
) {
    if (pending != null) {
        Dialog(onDismissRequest = { onConfirmImport(false) }) {
            AddSceneCard(pending, onCancel = { onConfirmImport(false) }, onAdd = { onConfirmImport(true) })
        }
    }
    if (problem != null) {
        val copy = importCopy(problem)
        val run: (ImportStep) -> Unit = { step ->
            onDismissProblem()
            when (step) {
                ImportStep.PICK_ANOTHER -> onPickAnother()
                ImportStep.UPDATE -> onUpdate()
                ImportStep.CLOSE -> Unit
            }
        }
        ProblemSheet(
            head = text(copy.head),
            text = text(copy.text),
            primary = text(copy.primary),
            onPrimary = { run(copy.primaryStep) },
            onDismiss = onDismissProblem,
            secondary = copy.secondary?.let { text(it) },
            onSecondary = copy.secondaryStep?.let { step -> { run(step) } },
            icon = if (copy.picture) ProblemIcon.PICTURE else ProblemIcon.ALERT,
        )
    }
}

// The sheet-coloured card the Night stage's dialogs share (the shape of RcConfirmDialog)
@Composable
private fun DialogCard(content: @Composable () -> Unit) {
    val c = RcTheme.colors
    val shape = RoundedCornerShape(28.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.sheet)
            .border(BorderStroke(1.dp, c.border), shape)
            .padding(24.dp),
    ) { content() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddSceneCard(pending: PendingPack, onCancel: () -> Unit, onAdd: () -> Unit) {
    val c = RcTheme.colors
    val frames = pending.previews.size
    DialogCard {
        Text(stringResource(R.string.import_dialogs_add, pending.pack.manifest.name), style = MaterialTheme.typography.headlineSmall, color = c.textPrimary)
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(R.string.import_dialogs_this_scene_came_from_outside),
            style = MaterialTheme.typography.bodyMedium,
            color = c.textSecondary,
        )
        if (pending.pack.scene != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                if (frames == 1) stringResource(R.string.import_dialogs_1_frame) else stringResource(R.string.market_scene_frames, frames),
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                color = c.textSecondary,
            )
        }
        Spacer(Modifier.height(16.dp))
        // A frame scene can have 300 of these, and every one has to be reachable
        Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                pending.previews.forEachIndexed { i, image ->
                    FrameTile(image, stringResource(R.string.import_dialogs_frame_of, i + 1, frames), Modifier.size(72.dp))
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RcSecondaryButton(stringResource(R.string.import_dialogs_cancel), onCancel, Modifier.weight(1f))
            RcPrimaryButton(stringResource(R.string.import_dialogs_add_2), onAdd, Modifier.weight(1f))
        }
    }
}
