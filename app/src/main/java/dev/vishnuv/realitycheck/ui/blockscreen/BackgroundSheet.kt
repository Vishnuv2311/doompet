package dev.vishnuv.realitycheck.ui.blockscreen

import dev.vishnuv.realitycheck.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vishnuv.realitycheck.blockscreen.Background
import dev.vishnuv.realitycheck.blockscreen.PALETTE
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcSecondaryButton
import dev.vishnuv.realitycheck.ui.home.sheetWell
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlinx.coroutines.launch

private const val COLUMNS = 6
private val SWATCH = 46.dp
private val RING_GAP = 5.dp

/**
 * The background picker: the photo tile, then [PALETTE], six to a row. It leaves the canvas undimmed, so a
 * colour can be judged where it lands. Done (or a tap outside) slides it away first, then [onDismiss].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BackgroundSheet(
    background: Background,
    photo: ImageBitmap?,
    onColour: (Int) -> Unit,
    onPhoto: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = RcTheme.colors
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    fun close() {
        if (closing) return
        closing = true
        scope.launch { state.hide() }.invokeOnCompletion { onDismiss() }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = c.sheet, scrimColor = Color.Transparent) {
        BackgroundSheetContent(background, photo, onColour, onPhoto, onDone = ::close)
    }
}

@Composable
internal fun BackgroundSheetContent(
    background: Background,
    photo: ImageBitmap?,
    onColour: (Int) -> Unit,
    onPhoto: () -> Unit,
    onDone: () -> Unit,
) {
    val c = RcTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = RcDimens.ScreenPadding)
            .padding(bottom = 16.dp),
    ) {
        Text(stringResource(R.string.background_background), style = MaterialTheme.typography.headlineSmall, color = c.textPrimary)
        Spacer(Modifier.height(16.dp))
        // null is the photo tile
        val cells: List<Int?> = listOf<Int?>(null) + PALETTE
        cells.chunked(COLUMNS).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                row.forEach { argb ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        if (argb == null) {
                            PhotoTile(background is Background.Photo, photo, onPhoto)
                        } else {
                            ColourSwatch(argb, on = (background as? Background.Colour)?.argb == argb, onClick = { onColour(argb) })
                        }
                    }
                }
                repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            stringResource(R.string.background_a_colour_replaces_the_photo),
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
            color = c.textSecondary,
        )
        Spacer(Modifier.height(16.dp))
        RcSecondaryButton(stringResource(R.string.background_done), onDone, Modifier.fillMaxWidth())
    }
}

// A swatch with room for the chosen ring around it; 56 dp to touch
@Composable
private fun Ringed(on: Boolean, label: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    val c = RcTheme.colors
    Box(
        Modifier
            .size(SWATCH + RING_GAP * 2)
            .clip(CircleShape)
            .then(if (on) Modifier.border(2.5.dp, c.textPrimary, CircleShape) else Modifier)
            .selectable(selected = on, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = label
                selected = on
            },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun ColourSwatch(argb: Int, on: Boolean, onClick: () -> Unit) {
    val line = if (RcTheme.colors.isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.10f)
    Ringed(on, stringResource(R.string.background_colour_06x).format(argb and 0xFFFFFF), onClick) {
        Box(
            Modifier.size(SWATCH).background(Color(argb), CircleShape).border(1.dp, line, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (on) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color(contrasting(argb)), modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun PhotoTile(on: Boolean, photo: ImageBitmap?, onClick: () -> Unit) {
    val c = RcTheme.colors
    Ringed(on, stringResource(R.string.background_photo_from_your_phone), onClick) {
        Box(Modifier.size(SWATCH).clip(CircleShape).background(sheetWell(c)), contentAlignment = Alignment.Center) {
            if (on && photo != null) {
                Image(photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Icon(Icons.Outlined.Image, contentDescription = null, tint = c.textPrimary, modifier = Modifier.size(22.dp))
            }
        }
    }
}

// ---- Previews: the sheet follows the theme ----

@Preview(name = "Background sheet, light", widthDp = 390)
@Composable
private fun BackgroundSheetLightPreview() = DoomPetTheme(darkTheme = false) {
    Box(Modifier.background(RcTheme.colors.sheet)) {
        BackgroundSheetContent(Background.Colour(PALETTE[10]), null, {}, {}, {})
    }
}

@Preview(name = "Background sheet, dark", widthDp = 390)
@Composable
private fun BackgroundSheetDarkPreview() = DoomPetTheme(darkTheme = true) {
    Box(Modifier.background(RcTheme.colors.sheet)) {
        BackgroundSheetContent(Background.Photo(), null, {}, {}, {})
    }
}
