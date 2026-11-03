package dev.vishnuv.realitycheck.ui.builder

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import kotlinx.coroutines.delay

// An Our AI scene's clips as rows of frames. The user selects the bad frames and pays to remake only those, or
// remakes the whole scene. The scene keeps playing its old frames until the new revision arrives.
@Composable
fun RedoScreen(
    localId: String,
    onDone: () -> Unit,
    onRemakeWhole: () -> Unit,
    onOpenSettings: () -> Unit,
    model: RedoViewModel = hiltViewModel(),
) {
    val state by model.state.collectAsState()
    var previewing by remember { mutableStateOf(false) }
    var playingRow by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(localId) { model.open(localId) }

    Column(
        Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onDone) { Text("Back") }
            Text("Fix frames", style = MaterialTheme.typography.headlineSmall)
        }
        Text("Tap the frames that look wrong. Only those get made again.")
        state.rows.forEach { row ->
            ClipRowView(
                row = row,
                thumbs = state.thumbs,
                selected = state.selected,
                playing = playingRow == row.name,
                onPlay = { playingRow = if (playingRow == row.name) null else row.name },
                onToggle = model::toggle,
            )
        }
        OutlinedTextField(
            value = state.note,
            onValueChange = model::setNote,
            label = { Text("Anything to keep in mind? (optional)") },
            placeholder = { Text("keep the same dog face") },
            modifier = Modifier.fillMaxWidth(),
        )
        val credits = state.credits
        Text(if (credits == null) "Credits: …" else "Credits: $credits")
        val price = state.price
        Button(onClick = model::remake, enabled = state.canRemake) {
            val count = state.selected.size
            Text(
                when {
                    count == 0 -> "Select frames to remake"
                    state.priceFailed -> "Couldn't get the price"
                    price == null -> "Getting the price…"
                    price == 0 -> "Remake $count ${if (count == 1) "frame" else "frames"} (free)"
                    else -> "Remake $count ${if (count == 1) "frame" else "frames"} ($price ${if (price == 1) "credit" else "credits"})"
                },
            )
        }
        if (state.priceFailed) TextButton(onClick = model::refreshPrice) { Text("Try again") }
        if (price != null && credits != null && credits < price) {
            Text("Not enough credits. Buy a pack in Settings.", style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = onOpenSettings) { Text("Open Settings") }
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        RedoProgress(state, onRetryFetch = model::retryFetch)
        if (state.fixed) OutlinedButton(onClick = { previewing = true }) { Text("Preview") }
        OutlinedButton(onClick = onRemakeWhole, enabled = !state.busy && state.job != null) {
            val whole = state.wholePrice
            Text(if (whole == null) "Remake whole scene" else "Remake whole scene ($whole ${if (whole == 1) "credit" else "credits"})")
        }
    }
    if (previewing) ScenePreviewDialog(prepare = model::preview, onDismiss = { previewing = false })
}

@Composable
private fun RedoProgress(state: RedoUiState, onRetryFetch: () -> Unit) {
    val redo = state.job?.redo
    when {
        state.starting -> Text("Starting…")
        redo?.running == true -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Text("${redo.framesDone} of ${redo.frames.size} frames. You can close DoomPet; we'll tell you when they're ready.")
        }
        state.fetchFailed -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Couldn't bring your new frames to this phone.", Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
            TextButton(onClick = onRetryFetch) { Text("Try again") }
        }
        state.fixed -> Text("Your new frames are in.")
        redo?.status == "failed" -> Text(
            (redo.error ?: "Couldn't remake those frames").trimEnd('.') + "." + if (redo.refunded) " Your credits are back." else "",
            color = MaterialTheme.colorScheme.error,
        )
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
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(row.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            if (row.playing.size > 1) TextButton(onClick = onPlay) { Text(if (playing) "Stop" else "Play") }
        }
        if (playing) LoopingClip(row, thumbs)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.frames.forEach { frame ->
                val on = frame in selected
                Box(
                    Modifier.size(FRAME_DP.dp).clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(if (on) 3.dp else 0.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                        .clickable { onToggle(frame) },
                ) {
                    thumbs[frame]?.let { Image(it, contentDescription = "Frame ${frame + 1}", modifier = Modifier.size(FRAME_DP.dp)) }
                }
            }
        }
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
    Box(Modifier.size(PLAY_DP.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        thumbs[row.playing[at]]?.let { Image(it, contentDescription = null, modifier = Modifier.size(PLAY_DP.dp)) }
    }
}

private const val FRAME_DP = 72
private const val PLAY_DP = 96
