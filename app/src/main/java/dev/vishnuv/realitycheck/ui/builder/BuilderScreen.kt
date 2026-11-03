package dev.vishnuv.realitycheck.ui.builder

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

// A new scene: made by Our AI, or brought in from the user's own. remaking: the installed scene whose whole
// scene is being made again.
@Composable
fun BuilderScreen(
    onDone: (String?) -> Unit,
    remaking: String? = null,
    onFixFrames: ((String) -> Unit)? = null,
    onImport: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    // Pictures were shared in from another app
    startOnYourAi: Boolean = false,
) {
    var ourAi by remember { mutableStateOf(!startOnYourAi) }
    Column(
        Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onDone(null) }) { Text("Back") }
            Text(if (remaking != null) "Remake whole scene" else "New scene", style = MaterialTheme.typography.headlineSmall)
        }
        if (remaking == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = ourAi, onClick = { ourAi = true }, label = { Text("Our AI") })
                FilterChip(selected = !ourAi, onClick = { ourAi = false }, label = { Text("Your AI") })
            }
        }
        if (ourAi || remaking != null) OurAiTab(remaking, onDone, onFixFrames, onOpenSettings) else YourAiTab(onDone, onImport)
    }
}

internal fun copyPrompt(context: Context, prompt: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("DoomPet prompt", prompt))
}

// An image the user copied (an AI app's Copy, a browser's copy image)
internal fun clipboardImage(context: Context): Uri? {
    val clip = context.getSystemService(ClipboardManager::class.java).primaryClip ?: return null
    if ((0 until clip.description.mimeTypeCount).none { clip.description.getMimeType(it).startsWith("image/") }) return null
    return (0 until clip.itemCount).firstNotNullOfOrNull { clip.getItemAt(it).uri }
}
