package dev.vishnuv.realitycheck.ui.onboarding

import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.R
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.ui.components.NightFooter
import dev.vishnuv.realitycheck.ui.components.RcAccentButton
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcIconButton
import dev.vishnuv.realitycheck.ui.components.RcTextAction
import dev.vishnuv.realitycheck.ui.components.RcTopBar
import dev.vishnuv.realitycheck.ui.components.rcContentWidth
import dev.vishnuv.realitycheck.ui.home.spotDrop
import dev.vishnuv.realitycheck.ui.home.spotRadius
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.Manrope
import dev.vishnuv.realitycheck.ui.theme.RcTheme

// The Accessibility screen: Google Play's prominent disclosure. Every path that leads the user to switch
// Accessibility on comes here first. "Open Settings" is the user's consent, "Not now" declines. Play reads
// this copy, so it says what ReelService does and no more or less than that.

fun accessibilityTitle(name: String): String = str(R.string.accessibility_to_see_reels_needs_accessibility, name)

data class ReadRow(val icon: ImageVector, val bold: String, val rest: String)

// What the service reads. The second line is not the mockup's "or anything in other apps": the service gets
// window events from every app and sees which one is in front (app limits need it), so that would be untrue.
// The third says an app limit can close an app. Settings' "What DoomPet reads" sheet shows this same list.
val READS: List<ReadRow> = listOf(
    ReadRow(Icons.Outlined.Visibility, str(R.string.accessibility_reads_what_s_on_screen), ", only to spot reels and count them."),
    ReadRow(Icons.Outlined.Lock, str(R.string.accessibility_never_reads_what_you_type), str(R.string.accessibility_in_other_apps_only_sees)),
    ReadRow(Icons.Outlined.Shield, str(R.string.accessibility_counts_stay_on_this_phone), " Nothing gets blocked unless you set an app limit."),
)

// The head row's stage. The pet is 100 dp in a 104 dp slot, and its light is drawn inside the stage's box, so
// the box is bigger than the slot and spills past it (the slot keeps its size in the layout). The box holds
// the pool in both themes: spotRadius gives the dark pool 97 dp, the light one 74 dp, and the light is
// centred spotDrop below the pet, so the pet sits 87 dp down a 194 dp box and the light 97 dp down it.
internal const val HEAD_PET_DP = 100
internal const val HEAD_SLOT_DP = 104
internal const val HEAD_STAGE_W_DP = 196
internal const val HEAD_STAGE_H_DP = 194
internal const val HEAD_PET_Y_DP = 87

// The demo needs a limit; with no throws the pet is at its first pose whatever it is
private const val HEAD_LIMIT = 30

// The stage is centred on the slot and then moved down (HEAD_STAGE_H_DP / 2 - HEAD_PET_Y_DP) so the pet's
// middle is the slot's middle. Its box then starts HEAD_PET_Y_DP - HEAD_SLOT_DP / 2 = 35 dp above the slot.
private const val STAGE_DROP_DP = HEAD_STAGE_H_DP / 2 - HEAD_PET_Y_DP

// How far above the slot the pool reaches. The light is centred spotDrop below the pet's middle, which is the
// slot's middle, so a pool's top is its radius less that drop and half the slot above the slot: light's is
// 12 dp, dark's 35 dp. The page leaves the larger for both themes, so switching theme never moves the content.
internal fun headTopRoomDp(): Float =
    listOf(false, true).maxOf { dark ->
        val r = spotRadius(HEAD_PET_DP.toFloat(), HEAD_STAGE_W_DP.toFloat(), dark)
        r - spotDrop(HEAD_PET_DP.toFloat(), dead = false) - HEAD_SLOT_DP / 2f
    }.coerceAtLeast(0f)

@Composable
fun AccessibilityScreen(
    name: String,
    prepare: suspend (Int) -> PreparedScene?,
    showBack: Boolean,
    onOpenSettings: () -> Unit,
    onNotNow: () -> Unit,
    onBack: () -> Unit,
    // Listed as on but stopped by the phone: the fix is turning it off and on, not on
    stopped: Boolean = false,
) {
    val c = RcTheme.colors
    // The caller decides what back does: leave, or close this screen
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().background(c.background).statusBarsPadding()) {
        if (showBack) {
            RcTopBar("", navigation = { RcIconButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back), onBack) })
        } else {
            Spacer(Modifier.height(12.dp))
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .rcContentWidth()
                .padding(horizontal = RcDimens.ScreenPadding),
        ) {
            // Room for the pool above the slot: the scroll viewport would cut it with a hard line
            Spacer(Modifier.height(headTopRoomDp().dp))
            HeadRow(name, prepare)
            Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                READS.forEach { ReadItem(it) }
            }
            Row(Modifier.padding(top = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.Info, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(16.dp))
                Text(
                    stringResource(R.string.accessibility_then_android_shows_its_own),
                    style = TextStyle(fontFamily = Manrope, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold),
                    color = c.textSecondary,
                )
            }
            SystemWarning()
            Spacer(Modifier.height(16.dp))
        }
        NightFooter {
            Column(Modifier.rcContentWidth()) {
                Text(
                    buildAnnotatedString {
                        append(stringResource(R.string.accessibility_next_in_settings_find))
                        withStyle(SpanStyle(color = c.textPrimary, fontWeight = FontWeight.SemiBold)) { append(stringResource(R.string.app_name)) }
                        append(stringResource(if (stopped) R.string.accessibility_and_turn_it_off_and_on else R.string.accessibility_and_switch_it_on))
                    },
                    style = TextStyle(fontFamily = Manrope, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
                    color = c.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                )
                RcAccentButton(stringResource(R.string.access_open_settings), onOpenSettings, Modifier.fillMaxWidth())
                RcTextAction(stringResource(R.string.keep_card_no), onNotNow, Modifier.fillMaxWidth().padding(top = 2.dp), color = c.textSecondary)
            }
        }
    }
}

@Composable
private fun HeadRow(name: String, prepare: suspend (Int) -> PreparedScene?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // The slot keeps its 104 dp in the layout; the stage is centred on it and runs past it on every side
        Box(Modifier.size(HEAD_SLOT_DP.dp), contentAlignment = Alignment.Center) {
            DemoStage(
                prepare = prepare,
                limit = HEAD_LIMIT,
                throws = 0,
                petSize = HEAD_PET_DP.dp,
                petY = HEAD_PET_Y_DP.dp,
                description = name,
                modifier = Modifier.requiredSize(HEAD_STAGE_W_DP.dp, HEAD_STAGE_H_DP.dp).offset(y = STAGE_DROP_DP.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            accessibilityTitle(name),
            style = TextStyle(fontFamily = Manrope, fontSize = 25.sp, lineHeight = 31.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
            color = RcTheme.colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ReadItem(row: ReadRow) {
    val c = RcTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(c.card), contentAlignment = Alignment.Center) {
            Icon(row.icon, contentDescription = null, tint = c.textPrimary, modifier = Modifier.size(18.dp))
        }
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = c.textPrimary, fontWeight = FontWeight.SemiBold)) { append(row.bold) }
                withStyle(SpanStyle(color = c.textSecondary)) { append(row.rest) }
            },
            style = TextStyle(fontFamily = Manrope, fontSize = 13.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium),
            modifier = Modifier.weight(1f).padding(top = 6.dp),
        )
    }
}

@Composable
private fun PreviewScreen(dark: Boolean, name: String, showBack: Boolean) {
    DoomPetTheme(darkTheme = dark) {
        AccessibilityScreen(name, { null }, showBack, {}, {}, {})
    }
}

@Preview(name = "Light", widthDp = 390, heightDp = 844)
@Composable
private fun AccessibilityLight() = PreviewScreen(dark = false, name = "Cat", showBack = false)

@Preview(name = "Dark", widthDp = 390, heightDp = 844)
@Composable
private fun AccessibilityDark() = PreviewScreen(dark = true, name = "Panda", showBack = true)

@Preview(name = "Long name, light", widthDp = 390, heightDp = 844)
@Composable
private fun AccessibilityLongLight() = PreviewScreen(dark = false, name = "A very long scene name that keeps going", showBack = true)

@Preview(name = "Long name, dark, big font", widthDp = 360, heightDp = 640, fontScale = 1.3f)
@Composable
private fun AccessibilityLongDark() = PreviewScreen(dark = true, name = "A very long scene name that keeps going", showBack = false)
