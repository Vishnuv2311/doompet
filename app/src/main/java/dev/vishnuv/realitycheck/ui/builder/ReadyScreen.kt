package dev.vishnuv.realitycheck.ui.builder

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.ui.components.NightFooter
import dev.vishnuv.realitycheck.ui.components.RcAccentButton
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcSecondaryButton
import dev.vishnuv.realitycheck.ui.components.RcTopBar
import dev.vishnuv.realitycheck.ui.components.rcContentWidth
import dev.vishnuv.realitycheck.ui.home.Stage
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme

// The scene stands on the stage at full size, alive; the stage's own height leaves 6 dp under it
private val READY_PET = 300.dp
private val READY_STAGE_HEIGHT = 400.dp
private val READY_PET_Y = READY_STAGE_HEIGHT - 6.dp - READY_PET / 2

private const val PREVIEW_LABEL = "Preview over a reel"
private const val FIX_LABEL = "Fix frames"

/**
 * A scene that has come to this phone. [prepare] builds it for the stage (decoding off the main thread);
 * [kind] is the line under the name (style and frames). [onFix] is null where a fix isn't offered.
 */
@Composable
fun ReadyScreen(
    name: String,
    kind: String,
    prepare: suspend (Int) -> PreparedScene?,
    onUse: () -> Unit,
    onPreview: () -> Unit,
    onFix: (() -> Unit)?,
    onBack: () -> Unit,
) {
    val c = RcTheme.colors
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().background(c.background)) {
        RcTopBar(title = "", navigation = { BackButton(onBack) })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Stage(
                prepare = prepare,
                count = 0,
                limit = 1,
                dead = false,
                description = "$name, your new scene",
                petY = READY_PET_Y,
                petSize = READY_PET,
                modifier = Modifier.fillMaxWidth().height(READY_STAGE_HEIGHT),
            )
            Column(
                Modifier.rcContentWidth().padding(horizontal = RcDimens.ScreenPadding, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Your scene is ready", style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                Spacer(Modifier.height(4.dp))
                Text(
                    name,
                    style = MaterialTheme.typography.headlineSmall,
                    color = c.textPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    kind,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = c.textSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
        NightFooter {
            RcAccentButton("Use this scene", onUse, Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            SideBySide(onPreview, onFix)
        }
    }
}

// Preview and Fix share a row if both labels fit in half of it; on a narrow screen or a big font they stack,
// because the buttons keep their label to one line
@Composable
private fun SideBySide(onPreview: () -> Unit, onFix: (() -> Unit)?) {
    if (onFix == null) {
        RcSecondaryButton(PREVIEW_LABEL, onPreview, Modifier.fillMaxWidth())
        return
    }
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // The buttons pad their label 20 dp on each side
        val widest: Dp = with(density) {
            maxOf(measurer.measure(PREVIEW_LABEL, style).size.width, measurer.measure(FIX_LABEL, style).size.width).toDp()
        } + 40.dp
        if (widest * 2 + 8.dp <= maxWidth) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RcSecondaryButton(PREVIEW_LABEL, onPreview, Modifier.weight(1f))
                RcSecondaryButton(FIX_LABEL, onFix, Modifier.weight(1f))
            }
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RcSecondaryButton(PREVIEW_LABEL, onPreview, Modifier.fillMaxWidth())
                RcSecondaryButton(FIX_LABEL, onFix, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun PreviewReady(dark: Boolean, onFix: (() -> Unit)?) = DoomPetTheme(darkTheme = dark) {
    ReadyScreen(
        name = "The Hamster Who Saw the Numbers",
        kind = "Cartoon · 20 frames",
        prepare = { null },
        onUse = {}, onPreview = {}, onFix = onFix, onBack = {},
    )
}

@Preview(name = "Ready, light", widthDp = 390, heightDp = 844)
@Composable
private fun ReadyLight() = PreviewReady(false, onFix = {})

@Preview(name = "Ready, dark", widthDp = 390, heightDp = 844)
@Composable
private fun ReadyDark() = PreviewReady(true, onFix = {})

@Preview(name = "Ready, no fix, light", widthDp = 390, heightDp = 844)
@Composable
private fun ReadyNoFixLight() = PreviewReady(false, onFix = null)

@Preview(name = "Ready, narrow, dark", widthDp = 320, heightDp = 640)
@Composable
private fun ReadyNarrowDark() = PreviewReady(true, onFix = {})
