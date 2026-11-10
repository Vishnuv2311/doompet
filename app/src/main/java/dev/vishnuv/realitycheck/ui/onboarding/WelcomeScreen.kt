package dev.vishnuv.realitycheck.ui.onboarding

import androidx.compose.ui.res.stringResource
import dev.vishnuv.realitycheck.ui.components.rcPressScale
import dev.vishnuv.realitycheck.ui.components.rememberRcPress
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.res.painterResource
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.overlay.SceneChoice
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.ui.components.RcAccentButton
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.rcButton
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// The pet's largest size and its share of the page's height; where its middle is, as a share of the height
private val WELCOME_PET_MAX = 250.dp
private const val WELCOME_PET_SHARE = 0.34f
private const val WELCOME_PET_AT = 0.35f

// The button is pinned this far above the navigation bar; the scrolling content stops this far above it
internal val PIN_ABOVE_NAV = 30.dp
internal val ABOVE_BUTTON = 16.dp

// First screen of a new install: the cat on the stage, which takes one hit on its own a second after it
// appears, and a pill to throw more. The count stays under the limit (see demoCount), so nothing dies here.
@Composable
fun WelcomeScreen(
    name: String,
    limit: Int,
    prepare: suspend (Int) -> PreparedScene?,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    copy: WelcomeCopy = welcomeCopy(SceneChoice.CAT.ref, limit),
) {
    val c = RcTheme.colors
    var throws by rememberSaveable { mutableIntStateOf(0) }
    // Saved, so a rotation after the first hit doesn't add another
    var autoDone by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    BoxWithConstraints(modifier.fillMaxSize().background(c.stageEdge)) {
        val page = maxHeight
        val petSize = minOf(WELCOME_PET_MAX, page * WELCOME_PET_SHARE)
        val petY = page * WELCOME_PET_AT
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().heightIn(min = page)) {
                DemoStage(
                    prepare = prepare,
                    limit = limit,
                    throws = throws,
                    petSize = petSize,
                    petY = petY,
                    description = name,
                    modifier = Modifier.matchParentSize(),
                    // Not a gate for any UI: it never fires when no scene could be made
                    onReady = {
                        if (!autoDone) {
                            scope.launch {
                                delay(AUTO_THROW_MS)
                                if (!autoDone) {
                                    autoDone = true
                                    if (canThrow(throws, limit)) throws++
                                }
                            }
                        }
                    },
                )
                Text(
                    stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleSmall,
                    color = c.textPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)))
                        .padding(top = 16.dp),
                )
                // The pill and the words start just under the pet's feet
                Column(
                    Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        .padding(top = petY + petSize / 2 + 14.dp, start = RcDimens.ScreenPadding, end = RcDimens.ScreenPadding)
                        .padding(bottom = pinnedRoom()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ThrowPill(copy, enabled = canThrow(throws, limit), onClick = { throws++ })
                    Spacer(Modifier.height(44.dp))
                    Text(
                        copy.title,
                        style = MaterialTheme.typography.displaySmall,
                        color = c.textPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        copy.line,
                        style = MaterialTheme.typography.bodyLarge,
                        color = c.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        PinnedButton(copy.button, onNext, Modifier.align(Alignment.BottomCenter))
    }
}

// How much the scrolling content leaves free at its end for the pinned button
@Composable
internal fun pinnedRoom(): Dp {
    val density = LocalDensity.current
    val nav = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
    return ABOVE_BUTTON + RcDimens.ButtonHeight + PIN_ABOVE_NAV + nav
}

// The orange action both screens pin to the bottom, full width inside the page padding
@Composable
internal fun PinnedButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    RcAccentButton(
        text,
        onClick,
        modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)))
            .padding(horizontal = RcDimens.ScreenPadding)
            .padding(bottom = PIN_ABOVE_NAV),
    )
}

// 44 dp of pill inside a 48 dp target: an outlined capsule with the arrow (or, for the baby, a mosquito), then the label
@Composable
private fun ThrowPill(copy: WelcomeCopy, enabled: Boolean, onClick: () -> Unit) {
    val c = RcTheme.colors
    val press = rememberRcPress()
    Box(
        Modifier
            .rcPressScale(press)
            .height(48.dp)
            .clip(CircleShape)
            .rcButton(copy.pill, enabled = enabled, press = press, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .height(44.dp)
                .alpha(if (enabled) 1f else 0.4f)
                .border(1.dp, c.textTertiary, CircleShape)
                .padding(start = 14.dp, end = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (copy.bites) {
                Image(painterResource(R.drawable.scene_mosquito_icon), contentDescription = null, modifier = Modifier.size(width = 30.dp, height = 28.dp))
            } else {
                ThrowArrow(Modifier.size(width = 34.dp, height = 13.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text(
                copy.pill,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Bold,
                color = c.textPrimary,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PreviewWelcome(dark: Boolean) = DoomPetTheme(darkTheme = dark) {
    WelcomeScreen("Cat", 30, prepare = { null }, onNext = {})
}

@Preview(name = "Welcome, light", widthDp = 390, heightDp = 844)
@Composable
private fun WelcomeLight() = PreviewWelcome(dark = false)

@Preview(name = "Welcome, dark", widthDp = 390, heightDp = 844)
@Composable
private fun WelcomeDark() = PreviewWelcome(dark = true)

@Preview(name = "Welcome, small, big font", widthDp = 360, heightDp = 640, fontScale = 1.3f)
@Composable
private fun WelcomeSmall() = PreviewWelcome(dark = false)
