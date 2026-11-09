package dev.vishnuv.realitycheck.ui.home

import android.animation.ValueAnimator
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.scene.VictimSize
import kotlinx.coroutines.isActive

// The website's artwork, cover crop, slow 12-second alternate pan and reel chrome.
// Only the landscape moves; the pet stays anchored so its size is easy to judge.
@Composable
internal fun PetSizeReel(today: Today, prepare: suspend (Int) -> PreparedScene?, percent: Int) {
    var loaded by remember(prepare) { mutableStateOf(false) }
    var failed by remember(prepare) { mutableStateOf(false) }
    val previewPrepare: suspend (Int) -> PreparedScene? = remember(prepare) {
        { px -> prepare(px).also { loaded = true; failed = it == null } }
    }
    var paused by rememberSaveable { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Accumulated active time survives pause/resume, without a jump back to the beginning.
    var elapsed by remember { mutableLongStateOf(0L) }
    var amount by remember { mutableFloatStateOf(0f) }
    val ease = remember { CubicBezierEasing(.42f, 0f, .58f, 1f) }
    // Only while the screen is resumed, as the market's stage: nothing moves behind a dialog or another app
    LaunchedEffect(paused, lifecycle) {
        if (!paused) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // Android's Remove animations setting suppresses the decorative pan.
            if (ValueAnimator.areAnimatorsEnabled()) {
                var previous = withInfiniteAnimationFrameNanos { it }
                while (isActive) {
                    withInfiniteAnimationFrameNanos { now ->
                        elapsed = (elapsed + now - previous) % 24_000_000_000L
                        previous = now
                        val phase = elapsed / 12_000_000_000f
                        amount = ease.transform(if (phase <= 1f) phase else 2f - phase)
                    }
                }
            }
        }
    }
    val scale = animateFloatAsState(percent / VictimSize.MAX.toFloat(), tween(160), label = "petPreviewSize")
    Box(Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF66776B))) {
        Image(
            painterResource(R.drawable.pet_size_reel), contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize().graphicsLayer {
                scaleX = 1.04f + .12f * amount
                scaleY = scaleX
                translationX = size.width * (-.01f + .03f * amount) * scaleX
            },
        )
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color.Transparent, .45f to Color.Transparent, 1f to Color.Black.copy(alpha = .6f))))
        Text(
            stringResource(R.string.pet_size_preview).uppercase(), color = Color.White,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 1.sp),
            modifier = Modifier.padding(12.dp).clip(CircleShape).background(Color(0x6617281D))
                .border(1.dp, Color.White.copy(alpha = .2f), CircleShape).padding(horizontal = 8.dp, vertical = 5.dp),
        )
        Text(stringResource(R.string.pet_size_live), color = Color.White.copy(alpha = .85f),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), modifier = Modifier.padding(start = 12.dp, top = 45.dp, end = 50.dp))
        IconButton(onClick = { paused = !paused }, modifier = Modifier.align(Alignment.TopEnd).padding(end = 4.dp)) {
            Icon(if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                stringResource(if (paused) R.string.pet_size_play else R.string.pet_size_pause), tint = Color.White, modifier = Modifier.size(20.dp))
        }
        // Decode once at the maximum size. Only the layer changes while the slider moves.
        Stage(
            prepare = previewPrepare, count = today.count, limit = today.limit, dead = today.dead,
            description = stageDescription(today), petY = 80.dp, petSize = VictimSize.dp(VictimSize.MAX).dp,
            modifier = Modifier.align(Alignment.BottomStart).padding(bottom = 60.dp).size(160.dp).graphicsLayer {
                scaleX = scale.value
                scaleY = scaleX
                transformOrigin = TransformOrigin(.5f, .9f)
            },
            still = true, light = false,
        )
        Column(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 14.dp, end = 48.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(stringResource(R.string.pet_size_creator), color = Color.White, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
            Text(stringResource(R.string.pet_size_caption), color = Color.White, style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp, lineHeight = 13.sp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                Text(stringResource(R.string.pet_size_music), color = Color.White, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp))
            }
        }
        // Sample reel chrome, not real social actions (same as the local website).
        Column(Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 16.dp).clearAndSetSemantics { },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.FavoriteBorder, null, tint = Color.White, modifier = Modifier.size(22.dp))
            Text(stringResource(R.string.pet_size_likes), color = Color.White, fontSize = 9.sp)
            Icon(Icons.AutoMirrored.Outlined.Chat, null, tint = Color.White, modifier = Modifier.size(20.dp))
            Text(stringResource(R.string.pet_size_comments), color = Color.White, fontSize = 9.sp)
            Icon(Icons.AutoMirrored.Rounded.Send, null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        val loadingLabel = stringResource(R.string.pet_size_loading)
        if (!loaded) CircularProgressIndicator(Modifier.align(Alignment.Center).size(24.dp).semantics { contentDescription = loadingLabel }, color = Color.White)
        if (failed) Text(stringResource(R.string.pet_size_preview_failed), color = Color.White, modifier = Modifier.align(Alignment.Center).background(Color.Black.copy(alpha = .7f)).padding(20.dp))
    }
}
