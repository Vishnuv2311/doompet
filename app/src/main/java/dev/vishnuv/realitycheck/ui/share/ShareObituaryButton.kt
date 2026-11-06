package dev.vishnuv.realitycheck.ui.share

import dev.vishnuv.realitycheck.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vishnuv.realitycheck.ui.components.rcButton
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme

// The dead home's second button: it shares the obituary card
@Composable
fun ShareObituaryButton(busy: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    val shape = RoundedCornerShape(16.dp)
    val label = if (busy) stringResource(R.string.share_obituary_button_writing_it_up) else stringResource(R.string.share_obituary_button_share_the_obituary)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(shape)
            .background(if (c.isDark) c.cardRaised else c.background)
            .border(1.dp, c.textTertiary, shape)
            .rcButton(label, enabled = !busy, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Share, contentDescription = null, tint = c.textPrimary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = c.textPrimary)
    }
}

@Preview(name = "Share, light", widthDp = 360)
@Composable
private fun ShareLight() = DoomPetTheme(darkTheme = false) { ShareObituaryButton(busy = false, onClick = {}) }

@Preview(name = "Share, dark", widthDp = 360)
@Composable
private fun ShareDark() = DoomPetTheme(darkTheme = true) { ShareObituaryButton(busy = false, onClick = {}) }

@Preview(name = "Share, busy", widthDp = 360)
@Composable
private fun ShareBusy() = DoomPetTheme(darkTheme = true) { ShareObituaryButton(busy = true, onClick = {}) }
