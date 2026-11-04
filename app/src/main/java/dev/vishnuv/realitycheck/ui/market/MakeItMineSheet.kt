package dev.vishnuv.realitycheck.ui.market

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vishnuv.realitycheck.market.Listing
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.rcButton
import dev.vishnuv.realitycheck.ui.components.tile
import dev.vishnuv.realitycheck.ui.components.tileLine
import dev.vishnuv.realitycheck.ui.home.spotDrop
import dev.vishnuv.realitycheck.ui.home.spotRadius
import dev.vishnuv.realitycheck.ui.home.spotlight
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme

// Make it mine: keep a listing's idea, change the victim. This sheet only picks the way. The photo, the frame
// count, the balance and the price come next in the Make composer, filled from the listing, because it already
// handles quotes, price changes, the upload, sign-in and the wait. Nothing about price is shown here: the price
// comes from sceneQuote, on the composer's button.
// "Add your photo" goes the Our AI way: that's where the photo is picked, and Your AI needs none.

private val BOX_H = 140.dp
private val THEIRS_VICTIM = 112.dp
private val THEIRS_BOTTOM = 6.dp
private val BOX_SHAPE = RoundedCornerShape(20.dp)

// The sheet around the content. The caller owns whether it is open (onDismiss closes it).
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MakeItMineSheet(
    listing: Listing,
    load: suspend (Listing, Int, Int) -> ImageBitmap?,
    onOurAi: () -> Unit,
    onYourAi: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = RcTheme.colors
    val px = with(LocalDensity.current) { THEIRS_VICTIM.roundToPx() }
    // Theirs is the victim before it is hit: the first stage's still
    val still by rememberStill(listing, 0, px, load)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.sheet,
        dragHandle = { BottomSheetDefaults.DragHandle(color = c.textTertiary) },
    ) {
        MakeItMineContent(listing.name, still, onOurAi, onYourAi)
    }
}

@Composable
internal fun MakeItMineContent(
    name: String,
    still: ImageBitmap?,
    onOurAi: () -> Unit,
    onYourAi: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = RcTheme.colors
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = RcDimens.ScreenPadding)
            .padding(bottom = 16.dp),
    ) {
        Text("Keep the idea. Change the victim.", style = MaterialTheme.typography.headlineSmall, color = c.textPrimary)
        Text(
            "Same throws and same stages as $name, with your photo as the victim.",
            style = MaterialTheme.typography.bodyMedium,
            color = c.textSecondary,
            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
        )
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Theirs(name, still, Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(20.dp))
            AddPhoto(onOurAi, Modifier.weight(1f))
        }
        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            WayRow("Our AI", "We make it. You get a notification.", end = null, onClick = onOurAi)
            WayRow("Your AI", "Copy the prompt into ChatGPT or Gemini.", end = "Free", onClick = onYourAi)
        }
    }
}

// The listing's victim on a small spotlight, labelled Theirs
@Composable
private fun Theirs(name: String, still: ImageBitmap?, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    val density = LocalDensity.current
    val stops = remember(c) { spotlight(c.stagePool, c.background, c.isDark) }
    val petPx = with(density) { THEIRS_VICTIM.toPx() }
    val petYPx = with(density) { (BOX_H - THEIRS_BOTTOM - THEIRS_VICTIM / 2).toPx() }
    Box(
        modifier
            .height(BOX_H)
            .clip(BOX_SHAPE)
            .background(c.background)
            .border(BorderStroke(1.dp, c.tileLine), BOX_SHAPE)
            .drawBehind {
                val centre = Offset(size.width / 2, petYPx + spotDrop(petPx, dead = false))
                drawRect(Brush.radialGradient(colorStops = stops, center = centre, radius = spotRadius(petPx, size.width, c.isDark)))
            }
            .clearAndSetSemantics { contentDescription = "Theirs: $name" },
    ) {
        still?.let {
            Image(
                it,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = THEIRS_BOTTOM).size(THEIRS_VICTIM),
            )
        }
        Tag("Theirs", Modifier.align(Alignment.TopStart).padding(8.dp))
    }
}

// The empty slot for the user's photo
@Composable
private fun AddPhoto(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    Column(
        modifier
            .height(BOX_H)
            .clip(BOX_SHAPE)
            .background(c.tile)
            .border(BorderStroke(1.5.dp, c.textTertiary), BOX_SHAPE)
            .rcButton("Add your photo", onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Icon(Icons.Rounded.AddAPhoto, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(26.dp))
        Text("Add your photo", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary)
    }
}

@Composable
private fun Tag(text: String, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    Text(
        text,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = c.textPrimary,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(c.cardRaised)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

// One way to make it: a name, a line, and what it costs when that is known without asking the server
@Composable
private fun WayRow(title: String, line: String, end: String?, onClick: () -> Unit) {
    val c = RcTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.card)
            .rcButton(listOfNotNull(title, line, end).joinToString(". "), onClick = onClick)
            .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
            Text(line, style = MaterialTheme.typography.bodySmall, color = c.textSecondary, modifier = Modifier.padding(top = 2.dp))
        }
        if (end != null) {
            Text(end, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(20.dp))
    }
}

// ---- Previews ----

@Composable
private fun PreviewMine(dark: Boolean) {
    DoomPetTheme(darkTheme = dark) {
        Box(Modifier.background(RcTheme.colors.sheet)) {
            MakeItMineContent("Moth vs Lamp", still = null, onOurAi = {}, onYourAi = {})
        }
    }
}

@Preview(name = "Make it mine, light", widthDp = 360)
@Composable
private fun MakeItMineLightPreview() = PreviewMine(false)

@Preview(name = "Make it mine, dark", widthDp = 411)
@Composable
private fun MakeItMineDarkPreview() = PreviewMine(true)
