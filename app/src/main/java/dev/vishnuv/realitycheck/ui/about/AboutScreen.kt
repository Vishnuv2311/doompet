package dev.vishnuv.realitycheck.ui.about

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import dev.vishnuv.realitycheck.BuildConfig
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.overlay.SceneStill
import dev.vishnuv.realitycheck.ui.components.LocalProblemPill
import dev.vishnuv.realitycheck.ui.components.RcChevron
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcIconButton
import dev.vishnuv.realitycheck.ui.components.RcTopBar
import dev.vishnuv.realitycheck.ui.components.rcContentWidth
import dev.vishnuv.realitycheck.ui.components.rememberMotionOn
import dev.vishnuv.realitycheck.ui.settings.GroupRow
import dev.vishnuv.realitycheck.ui.settings.OpenIcon
import dev.vishnuv.realitycheck.ui.settings.RowIcon
import dev.vishnuv.realitycheck.ui.settings.SettingsGroup
import dev.vishnuv.realitycheck.ui.settings.openLicences
import dev.vishnuv.realitycheck.ui.settings.openLink
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// The maker's page: the cat with the app icon, one line and its signature, the code, the licences and the
// version. Its motion plays once on one clock and then stops (docs/superpowers/specs/2026-11-07-about-and-feedback-design.md).

private const val BLINK_AT = 900f
private const val BLINK_MS = 260f
private const val ICON_MS = 460f
private const val RISE_MS = 280f
private const val RISE_GAP = 50f
private const val RISE_ITEMS = 3
private const val CLOCK_MS = BLINK_AT + BLINK_MS

// A small overshoot, so the icon lands a touch big and settles
private val Spring: Easing = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)

// repoUrl: where "Read the code" goes, from config/app; null hides the row (the code isn't public yet)
@Composable
fun AboutScreen(repoUrl: String?, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val pill = LocalProblemPill.current
    val motion = rememberMotionOn()
    // One clock in milliseconds; with animations off it starts at the end, so everything just appears
    val clock = remember { Animatable(if (motion) 0f else CLOCK_MS) }
    LaunchedEffect(motion) {
        if (motion) clock.animateTo(CLOCK_MS, tween(CLOCK_MS.toInt(), easing = LinearEasing))
    }
    val cat by produceState<Bitmap?>(null) {
        value = withContext(Dispatchers.Default) {
            SceneStill.healthyCat(context.applicationContext, 480)
        }
    }
    val icon = remember {
        runCatching { context.packageManager.getApplicationIcon(context.packageName).toBitmap(192, 192) }.getOrNull()
    }
    val c = RcTheme.colors
    Column(
        modifier
            .background(c.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
            .verticalScroll(rememberScrollState())
            .rcContentWidth(),
    ) {
        RcTopBar(
            title = stringResource(R.string.about_title),
            navigation = { RcIconButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back), onClick = onBack) },
        )
        Column(
            Modifier.fillMaxWidth().padding(horizontal = RcDimens.ScreenPadding).padding(top = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // The cat sits low in the box; the icon badge sits at its top right corner
            Box(Modifier.size(width = 220.dp, height = 176.dp)) {
                cat?.let {
                    Image(
                        it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .size(160.dp)
                            .graphicsLayer {
                                transformOrigin = TransformOrigin(0.5f, 0.4f)
                                // Once: down to 90% and back over 260 ms, from 900 ms
                                val t = ((clock.value - BLINK_AT) / BLINK_MS).coerceIn(0f, 1f)
                                scaleY = if (t <= 0f || t >= 1f) 1f else 1f - 0.1f * (1f - kotlin.math.abs(2f * t - 1f))
                            },
                    )
                }
                icon?.let {
                    Image(
                        it.asImageBitmap(), contentDescription = null,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = (-4).dp)
                            .size(64.dp)
                            .graphicsLayer {
                                val t = (clock.value / ICON_MS).coerceIn(0f, 1f)
                                val grow = 0.7f + 0.3f * Spring.transform(t)
                                scaleX = grow; scaleY = grow
                                alpha = t
                            }
                            .clip(CircleShape),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.about_line),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = c.textPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.about_signed),
                style = MaterialTheme.typography.labelLarge,
                color = c.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Column(
            Modifier.padding(horizontal = RcDimens.ScreenPadding).padding(top = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // The pieces below rise one after another; without the code row the rest moves up one place
            val after = if (repoUrl != null) 1 else 0
            if (repoUrl != null) {
                Box(Modifier.rise(clock, 0)) {
                    SettingsGroup {
                        GroupRow(
                            title = stringResource(R.string.about_read_code),
                            subtitle = stringResource(R.string.about_read_code_sub),
                            leading = {
                                // The GitHub mark in the ink circle
                                RowCircleInk { Icon(ImageVector.vectorResource(R.drawable.ic_github), null, tint = c.onInk, modifier = Modifier.size(20.dp)) }
                            },
                            trailing = { OpenIcon() },
                            label = stringResource(R.string.about_read_code) + ". " + stringResource(R.string.about_read_code_sub),
                            onClick = { openLink(context, repoUrl, pill) },
                        )
                    }
                }
            }
            Box(Modifier.rise(clock, after)) {
                SettingsGroup {
                    GroupRow(
                        title = stringResource(R.string.settings_licences),
                        leading = { RowIcon(Icons.Outlined.Description) },
                        trailing = { RcChevron() },
                        onClick = { openLicences(context) },
                    )
                }
            }
            Text(
                stringResource(R.string.about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = c.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp).rise(clock, after + 1),
            )
        }
        Spacer(Modifier.navigationBarsPadding().height(32.dp))
    }
}

// Each piece rises 8 dp and fades in over 280 ms, 50 ms after the one before
private fun Modifier.rise(clock: Animatable<Float, *>, index: Int): Modifier = graphicsLayer {
    val t = ((clock.value - index * RISE_GAP) / RISE_MS).coerceIn(0f, 1f)
    val e = FastOutSlowInEasing.transform(t)
    alpha = e
    translationY = (1f - e) * 8.dp.toPx()
}

@Composable
private fun RowCircleInk(content: @Composable () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(CircleShape).background(RcTheme.colors.ink),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Preview(name = "Light", widthDp = 360, heightDp = 760)
@Composable
private fun LightAbout() = DoomPetTheme(darkTheme = false) {
    AboutScreen("https://github.com/Vishnuv2311/RealityCheck", onBack = {}, modifier = Modifier.fillMaxSize())
}

@Preview(name = "Dark", widthDp = 360, heightDp = 760)
@Composable
private fun DarkAbout() = DoomPetTheme(darkTheme = true) {
    // As it ships until config/app names the public repo: no code row
    AboutScreen(repoUrl = null, onBack = {}, modifier = Modifier.fillMaxSize())
}
