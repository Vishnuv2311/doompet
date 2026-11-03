package dev.vishnuv.realitycheck.ui.builder

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel

// Words and/or a photo, a frame count with its price, then Make. Progress and the finished scene show here too.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OurAiTab(
    remaking: String?,
    onDone: (String?) -> Unit,
    onFixFrames: ((String) -> Unit)?,
    onOpenSettings: () -> Unit,
    model: MakeViewModel = hiltViewModel(),
) {
    val state by model.state.collectAsState()
    val context = LocalContext.current
    var previewing by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(remaking) { model.open(remaking) }
    DisposableEffect(Unit) { onDispose { model.left() } }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) model.setPhoto(uri)
    }
    // "Your scene is ready" comes as a notification. Whatever the answer, the job goes ahead.
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { model.make() }
    val made = state.madeLocalId

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("DoomPet's AI makes every frame from your words, your photo, or both.")
        OutlinedTextField(
            value = state.description,
            onValueChange = model::setDescription,
            label = { Text("What's the scene?") },
            placeholder = { Text("my red car, people throw stones at it") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            state.photoThumb?.let {
                Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)))
            }
            OutlinedButton(onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                Text(if (state.photo == null) "Add a photo (optional)" else "Change photo")
            }
            if (state.photo != null) TextButton(onClick = { model.setPhoto(null) }) { Text("Remove") }
        }
        Text("Style")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KitStyle.entries.forEach { style ->
                FilterChip(selected = state.style == style, onClick = { model.setStyle(style) }, label = { Text(style.label) })
            }
        }
        Text("Frames")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.stops.forEach { frames ->
                FilterChip(selected = state.frames == frames, onClick = { model.setFrames(frames) }, label = { Text("$frames") })
            }
        }
        Text("More frames move more smoothly.", style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Ultra Thinking")
                Text("Makes each frame one by one, more accurately.", style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = state.ultra, onCheckedChange = model::setUltra)
        }
        when {
            !model.signInReady -> Text("Our AI isn't available in this version yet.")
            !state.signedIn -> Button(onClick = { model.signIn(context) }) { Text("Sign in with Google") }
            else -> {
                val credits = state.credits
                Text(if (credits == null) "Credits: …" else "Credits: $credits")
                MakeButton(state) {
                    if (Build.VERSION.SDK_INT >= 33 &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else model.make()
                }
                if (state.priceFailed) TextButton(onClick = model::refreshPrice) { Text("Try again") }
                val price = state.price
                if (price != null && credits != null && credits < price) {
                    Text("Not enough credits. Buy a pack in Settings.", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = onOpenSettings) { Text("Open Settings") }
                }
            }
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Progress(state, onRetryFetch = model::retryFetch)
        if (made != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { previewing = made }) { Text("Preview") }
                Button(onClick = { model.finish(); onDone(made) }) { Text("Use this scene") }
            }
            if (onFixFrames != null) TextButton(onClick = { onFixFrames(made) }) { Text("Fix frames") }
        }
    }
    previewing?.let { id -> ScenePreviewDialog(prepare = { px -> model.preview(id, px) }, onDismiss = { previewing = null }) }
}

@Composable
private fun MakeButton(state: MakeState, onClick: () -> Unit) {
    val price = state.price
    Button(onClick = onClick, enabled = state.canMake) {
        Text(
            when {
                state.priceFailed -> "Couldn't get the price"
                price == null -> "Getting the price…"
                price == 1 -> "Make it (1 credit)"
                else -> "Make it ($price credits)"
            },
        )
    }
}

@Composable
private fun Progress(state: MakeState, onRetryFetch: () -> Unit) {
    val job = state.job
    when {
        state.starting -> Busy("Starting…")
        job == null -> {}
        job.running -> Busy(
            (if (job.framesDone == 0) "Planning your scene…" else "${job.framesDone} of ${job.framesTotal} frames") +
                " You can close DoomPet; we'll tell you when it's ready.",
        )
        job.status == "done" -> when {
            state.madeLocalId != null -> Text("Your scene is ready.")
            state.fetchFailed -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Couldn't bring your scene to this phone.", Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
                TextButton(onClick = onRetryFetch) { Text("Try again") }
            }
            else -> Busy("Almost there…")
        }
        else -> Text(
            (job.error ?: "Couldn't make your scene").trimEnd('.') + "." + if (job.refunded) " Your credits are back." else "",
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun Busy(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        Text(text)
    }
}
