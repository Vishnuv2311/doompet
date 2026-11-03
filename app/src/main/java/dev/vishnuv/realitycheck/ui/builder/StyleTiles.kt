package dev.vishnuv.realitycheck.ui.builder

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.ui.components.RcCheckBadge
import dev.vishnuv.realitycheck.ui.components.tile
import dev.vishnuv.realitycheck.ui.components.tileLine
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme

/** The picture that shows what a style looks like: the first frame of one of the sample scenes. */
@DrawableRes
fun KitStyle.sample(): Int = when (this) {
    KitStyle.CARTOON -> R.drawable.style_cartoon
    KitStyle.CLAY -> R.drawable.style_clay
    KitStyle.PIXEL -> R.drawable.style_pixel
    KitStyle.PHOTO -> R.drawable.style_photo
}

/** The four styles as equal square tiles, one chosen. */
@Composable
fun StyleTiles(selected: KitStyle, onSelect: (KitStyle) -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    Row(
        modifier = modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        KitStyle.entries.forEach { style ->
            val on = style == selected
            val shape = RoundedCornerShape(20.dp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(shape)
                    .selectable(selected = on, role = Role.RadioButton, onClick = { onSelect(style) }),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(shape)
                        .background(c.tile)
                        .border(BorderStroke(1.dp, c.tileLine), shape),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painterResource(style.sample()),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(0.92f),
                    )
                    if (on) {
                        Box(Modifier.fillMaxSize().border(BorderStroke(2.5.dp, c.textPrimary), shape))
                        RcCheckBadge(Modifier.align(Alignment.TopEnd).padding(8.dp), size = 22.dp)
                    }
                }
                Text(
                    style.label,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                    color = if (on) c.textPrimary else c.textSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                )
            }
        }
    }
}

@Preview(name = "Style tiles", widthDp = 360)
@Composable
private fun StyleTilesPreview() = Column {
    listOf(false, true).forEach { dark ->
        DoomPetTheme(darkTheme = dark) {
            Box(Modifier.background(RcTheme.colors.background).padding(16.dp)) {
                StyleTiles(selected = KitStyle.CLAY, onSelect = {})
            }
        }
    }
}
