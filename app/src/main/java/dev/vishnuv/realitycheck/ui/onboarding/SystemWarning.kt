package dev.vishnuv.realitycheck.ui.onboarding

import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.R
import androidx.compose.ui.res.stringResource
import android.content.Context
import android.graphics.drawable.AdaptiveIconDrawable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.Manrope
import dev.vishnuv.realitycheck.ui.theme.RcTheme

// The colours of the drawn Android warning. They are Android's own, not the app's: the drawing has to look
// like the dialog the user is about to meet. The dark body is lighter than the mockup's #8E8E93, which reads
// 4.3:1 on the dark surface.
data class SysDialogColors(
    val surface: Color,
    val line: Color,
    val accent: Color,
    val title: Color,
    val body: Color,
)

val LightSysDialog = SysDialogColors(
    surface = Color(0xFFFFFFFF),
    line = Color(0xFFE3E3E6),
    accent = Color(0xFF0B57D0),
    title = Color(0xFF1C1C1E),
    body = Color(0xFF6E6E73),
)

val DarkSysDialog = SysDialogColors(
    surface = Color(0xFF2B2A2F),
    line = Color(0xFF3A393E),
    accent = Color(0xFFA8C7FA),
    title = Color(0xFFF2F2F3),
    body = Color(0xFF9A9A9F),
)

private const val WARNING_DESCRIPTION =
    "Drawing of Android's warning: Allow DoomPet to have full control of your device? Buttons Allow and Deny."

/**
 * A drawing of the warning Android shows when an Accessibility service is switched on, so the user knows what
 * is coming. It is a picture, not a control: nothing in it is clickable and it says so to TalkBack.
 */
@Composable
fun SystemWarning(modifier: Modifier = Modifier) {
    val d = if (RcTheme.colors.isDark) DarkSysDialog else LightSysDialog
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            // The soft shadow is light's only; in dark the outline alone holds the edge
            .then(if (RcTheme.colors.isDark) Modifier else Modifier.shadow(10.dp, shape, ambientColor = Color(0x1F000000), spotColor = Color(0x1F000000)))
            .clip(shape)
            .background(d.surface)
            .border(1.dp, d.line, shape)
            .padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 2.dp)
            .clearAndSetSemantics { contentDescription = WARNING_DESCRIPTION },
    ) {
        AppIcon(Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.system_warning_allow_doompet_to_have_full),
            style = TextStyle(fontFamily = Manrope, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
            color = d.title,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.system_warning_full_control_is_appropriate_for),
            style = TextStyle(fontFamily = Manrope, fontSize = 11.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
            color = d.body,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        SysItem(Icons.Outlined.Visibility, stringResource(R.string.system_warning_view_and_control_screen), stringResource(R.string.system_warning_it_can_read_all_content), d)
        SysItem(
            Icons.Outlined.Bolt,
            stringResource(R.string.system_warning_view_and_perform_actions),
            stringResource(R.string.system_warning_it_can_track_your_interactions),
            d,
        )
        Spacer(Modifier.height(10.dp))
        SysButton(stringResource(R.string.guide_button_allow), d)
        SysButton(stringResource(R.string.guide_button_deny), d)
    }
}

@Composable
private fun SysItem(icon: ImageVector, title: String, body: String, d: SysDialogColors) {
    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, contentDescription = null, tint = d.accent, modifier = Modifier.padding(top = 1.dp).size(16.dp))
        Column {
            Text(
                title,
                style = TextStyle(fontFamily = Manrope, fontSize = 12.5.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold),
                color = d.title,
            )
            Text(
                body,
                style = TextStyle(fontFamily = Manrope, fontSize = 11.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium),
                color = d.body,
            )
        }
    }
}

// Both buttons are drawn by this one function, so Allow and Deny cannot differ in size, weight or colour
@Composable
private fun SysButton(label: String, d: SysDialogColors) {
    val line = d.line
    Box(
        Modifier
            .fillMaxWidth()
            .height(36.dp)
            .drawBehind { drawRect(line, size = Size(size.width, 1.dp.toPx())) },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = TextStyle(fontFamily = Manrope, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
            color = d.accent,
        )
    }
}

// The launcher icon, round at 28 dp. An adaptive icon is drawn on a 108 dp canvas of which the middle 72 dp
// shows, so it is rendered at 108/72 of its size and the circle cuts it to what a launcher shows.
@Composable
private fun AppIcon(modifier: Modifier) {
    val context = LocalContext.current
    val icon = remember(context) { launcherIcon(context, ICON_DP * ADAPTIVE_BLEED) }
    Box(modifier.size(ICON_DP.dp).clip(CircleShape), contentAlignment = Alignment.Center) {
        if (icon != null) {
            Image(icon.first, contentDescription = null, modifier = Modifier.requiredSize((ICON_DP * (if (icon.second) ADAPTIVE_BLEED else 1f)).dp))
        }
    }
}

private const val ICON_DP = 28
private const val ADAPTIVE_BLEED = 108f / 72f

// The icon bitmap and whether it was adaptive; null if the package manager can't give one
private fun launcherIcon(context: Context, sizeDp: Float): Pair<ImageBitmap, Boolean>? = try {
    val drawable = context.packageManager.getApplicationIcon(context.packageName)
    val px = (sizeDp * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)
    drawable.toBitmap(px, px).asImageBitmap() to (drawable is AdaptiveIconDrawable)
} catch (e: Exception) {
    null
}

@Preview(name = "System warning", widthDp = 360)
@Composable
private fun SystemWarningPreview() {
    Column {
        listOf(false, true).forEach { dark ->
            DoomPetTheme(darkTheme = dark) {
                Box(Modifier.fillMaxWidth().background(RcTheme.colors.background).padding(20.dp)) { SystemWarning() }
            }
        }
    }
}
