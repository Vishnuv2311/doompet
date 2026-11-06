package dev.vishnuv.realitycheck.ui.builder

import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vishnuv.realitycheck.ui.market.rememberAnimationsOn
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlinx.coroutines.delay

// The way into the Scene Kit from the Your AI tab (option A of .agent/scene-kit-entry): one outlined card above the
// steps, so it's seen without scrolling. Its tile plays the kit's snowman calm, then one hit, the first time it
// shows, then holds.
@Composable
internal fun KitCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    val shape = RoundedCornerShape(22.dp)
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.985f else 1f, tween(120), label = "press")
    // Orange text is too faint on the light card, so light mode takes a deeper orange
    val tag = if (c.isDark) c.accent else Color(0xFFB04F00)
    val title = stringResource(R.string.kit_card_got_claude_code_or_codex)
    val text = stringResource(R.string.kit_card_it_makes_the_whole_scene)
    Row(
        modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(c.accent.copy(alpha = if (c.isDark) 0.14f else 0.10f))
            .border(1.5.dp, c.accent, shape)
            .clickable(interactionSource = press, indication = null, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = str(R.string.kit_card_free_on_a_computer, title, text)
                role = Role.Button
                onClick { onClick(); true }
            }
            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        KitThumb()
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(stringResource(R.string.kit_card_free_on_a_computer_2), fontSize = 11.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.2.sp, color = tag)
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = c.textPrimary)
            Text(text, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        }
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = c.textPrimary,
            modifier = Modifier.padding(start = 6.dp).size(20.dp),
        )
    }
}

// The snowman on a dark tile, as in the guide's terminal
@Composable
private fun KitThumb() {
    val context = LocalContext.current
    val scene by produceState<KitScene?>(null) { value = loadKitScene(context) }
    val animationsOn = rememberAnimationsOn()
    // Once per visit to the tab; a turn of the phone doesn't play it again
    var played by rememberSaveable { mutableStateOf(false) }
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(scene) {
        val s = scene ?: return@LaunchedEffect
        if (played || !animationsOn) return@LaunchedEffect
        delay(500)
        for (name in listOf("calm0", "hit0")) {
            val clip = s.clips[name] ?: continue
            for (f in clip.frames) {
                frame = f
                delay((1000 / clip.fps).toLong())
            }
        }
        frame = 0
        played = true
    }
    Box(
        Modifier.size(58.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF161618)),
        contentAlignment = Alignment.Center,
    ) {
        scene?.let { Image(it.frames[frame], contentDescription = null, modifier = Modifier.size(50.dp)) }
    }
}
