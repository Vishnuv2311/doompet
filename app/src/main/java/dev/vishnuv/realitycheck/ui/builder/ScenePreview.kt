package dev.vishnuv.realitycheck.ui.builder

import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.R
import androidx.compose.ui.res.stringResource
import android.content.Context
import android.widget.FrameLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.doOnLayout
import dev.vishnuv.realitycheck.overlay.LayoutHost
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.overlay.SceneOverlay
import dev.vishnuv.realitycheck.overlay.ScenePlayer
import dev.vishnuv.realitycheck.scene.Motion
import dev.vishnuv.realitycheck.ui.components.ProblemLine
import dev.vishnuv.realitycheck.ui.components.RcAccentButton
import dev.vishnuv.realitycheck.ui.components.RcChoiceChip
import dev.vishnuv.realitycheck.ui.components.RcSecondaryButton
import dev.vishnuv.realitycheck.ui.components.RcTextAction
import dev.vishnuv.realitycheck.ui.theme.RcTheme

// What the preview plays over: reels can be bright or dark, and a dark background shows the edges a
// background remover left behind
private enum class Backdrop(val label: String, val brush: Brush) {
    LIGHT(str(R.string.scene_preview_light_reel), Brush.verticalGradient(listOf(Color(0xFFF4F1EA), Color(0xFFD9D4C7)))),
    DARK(str(R.string.scene_preview_dark_reel), Brush.verticalGradient(listOf(Color(0xFF1B1B1F), Color(0xFF050506)))),
    BUSY(str(R.string.scene_preview_busy_reel), Brush.linearGradient(listOf(Color(0xFF3A7BD5), Color(0xFFE96443), Color(0xFF2E8B57), Color(0xFFF2C94C)))),
}

// The scene playing with the real overlay code, at the real size, before it is saved. Hits run up to a
// short practice limit so every stage shows within a few taps.
@Composable
fun ScenePreviewDialog(prepare: suspend (sizePx: Int) -> PreparedScene?, onDismiss: () -> Unit) {
    val sizePx = with(LocalDensity.current) { SceneOverlay.TARGET_DP.dp.roundToPx() }
    val scene by produceState<PreviewLoad>(PreviewLoad.Loading) {
        value = prepare(sizePx)?.let(PreviewLoad::Ready) ?: PreviewLoad.Failed
    }
    var backdrop by remember { mutableStateOf(Backdrop.LIGHT) }
    var count by remember { mutableIntStateOf(0) }
    val player = remember { PreviewPlayer(sizePx) }
    DisposableEffect(Unit) { onDispose(player::release) }

    val c = RcTheme.colors
    val shape = RoundedCornerShape(28.dp)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .clip(shape)
                .background(c.sheet)
                .border(BorderStroke(1.dp, c.border), shape)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.scene_preview_preview_over_a_reel), style = MaterialTheme.typography.headlineSmall, color = c.textPrimary)
            Text(
                stringResource(R.string.scene_preview_real_size_as_it_sits, PRACTICE_LIMIT),
                style = MaterialTheme.typography.bodyMedium,
                color = c.textSecondary,
            )
            Box(
                Modifier.fillMaxWidth().height(PREVIEW_HEIGHT_DP.dp).clip(RoundedCornerShape(16.dp)).background(backdrop.brush),
                contentAlignment = Alignment.Center,
            ) {
                when (val s = scene) {
                    PreviewLoad.Loading -> CircularProgressIndicator(color = c.textPrimary)
                    PreviewLoad.Failed -> ProblemLine(
                        stringResource(R.string.scene_preview_won_t_play),
                        modifier = Modifier.padding(horizontal = 16.dp),
                        action = stringResource(R.string.builder_problem_close),
                        onAction = onDismiss,
                        boxed = true,
                    )
                    is PreviewLoad.Ready -> AndroidView(
                        factory = { context -> player.attach(context, s.scene) },
                        modifier = Modifier.fillMaxWidth().height(PREVIEW_HEIGHT_DP.dp),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Backdrop.entries.forEach { b ->
                    RcChoiceChip(b.label, selected = backdrop == b, onClick = { backdrop = b }, modifier = Modifier.weight(1f))
                }
            }
            Text(
                if (count >= PRACTICE_LIMIT) stringResource(R.string.scene_preview_hit_of_final, count, PRACTICE_LIMIT) else stringResource(R.string.scene_preview_hit_of, count, PRACTICE_LIMIT),
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                color = c.textPrimary,
            )
            val ready = scene is PreviewLoad.Ready
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RcAccentButton(
                    stringResource(R.string.scene_preview_throw), { count = player.throwAt(count, 1) }, Modifier.weight(1f),
                    enabled = ready && count < PRACTICE_LIMIT,
                )
                RcSecondaryButton(
                    stringResource(R.string.scene_preview_throw_3), { count = player.throwAt(count, 3) }, Modifier.weight(1f),
                    enabled = ready && count < PRACTICE_LIMIT,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                RcTextAction(stringResource(R.string.scene_preview_start_over), { count = player.restart() }, enabled = ready && count > 0)
                RcTextAction(stringResource(R.string.background_done), onDismiss)
            }
        }
    }
}

private sealed interface PreviewLoad {
    data object Loading : PreviewLoad
    data object Failed : PreviewLoad
    class Ready(val scene: PreparedScene) : PreviewLoad
}

// Owns the preview's scene player. Starting over builds the scene again, so shots still in the air
// can't land on the fresh one.
private class PreviewPlayer(private val sizePx: Int) {
    private var overlay: ScenePlayer? = null
    private var layout: FrameLayout? = null
    private var scene: PreparedScene? = null

    fun attach(context: Context, prepared: PreparedScene): FrameLayout = FrameLayout(context).also {
        layout = it
        scene = prepared
        // After the layout pass: views added during it are never measured
        it.doOnLayout { laidOut -> laidOut.post { start() } }
    }

    fun throwAt(count: Int, shots: Int): Int {
        val o = overlay ?: return count
        var n = count
        repeat(shots) {
            if (n < PRACTICE_LIMIT) o.hit(++n, PRACTICE_LIMIT, Motion.FULL, spaced = false)
        }
        return n
    }

    fun restart(): Int {
        start()
        return 0
    }

    fun release() {
        overlay?.release()
        overlay = null
    }

    private fun start() {
        val layout = layout ?: return
        val scene = scene ?: return
        release()
        overlay = scene.player(layout.context, LayoutHost(layout), sizePx, motion = { Motion.FULL }, alwaysOn = false)
            .also { it.show(0, PRACTICE_LIMIT) }
    }
}

private const val PRACTICE_LIMIT = 8
private const val PREVIEW_HEIGHT_DP = 300
