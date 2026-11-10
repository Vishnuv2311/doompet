package dev.vishnuv.realitycheck.ui.limits

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.ui.components.rcClickable
import dev.vishnuv.realitycheck.ui.components.rcPressScale
import dev.vishnuv.realitycheck.ui.components.rememberRcPress
import androidx.compose.ui.res.stringResource
import android.content.Context
import android.graphics.BitmapFactory
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.vishnuv.realitycheck.blockscreen.Align
import dev.vishnuv.realitycheck.blockscreen.Background
import dev.vishnuv.realitycheck.blockscreen.BlockDesign
import dev.vishnuv.realitycheck.blockscreen.BlockScreens
import dev.vishnuv.realitycheck.blockscreen.DesignFont
import dev.vishnuv.realitycheck.blockscreen.PALETTE
import dev.vishnuv.realitycheck.blockscreen.Pill
import dev.vishnuv.realitycheck.blockscreen.TextLayer
import dev.vishnuv.realitycheck.limits.LimitGrace
import dev.vishnuv.realitycheck.limits.OPENS_PER_DAY
import dev.vishnuv.realitycheck.limits.OPEN_WAIT_S
import dev.vishnuv.realitycheck.ui.blockscreen.DesignCanvas
import dev.vishnuv.realitycheck.ui.components.RcTextAction
import java.io.File
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.Color as ComposeColor
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.data.ReelDayDao
import dev.vishnuv.realitycheck.data.SettingsRepository
import dev.vishnuv.realitycheck.data.ThemeMode
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.overlay.SceneChoice
import dev.vishnuv.realitycheck.overlay.Scenes
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.ui.MainActivity
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcAccentButton
import dev.vishnuv.realitycheck.ui.components.rcContentWidth
import dev.vishnuv.realitycheck.ui.home.Stage
import dev.vishnuv.realitycheck.ui.home.Today
import dev.vishnuv.realitycheck.ui.home.endingOf
import dev.vishnuv.realitycheck.ui.home.sceneName
import dev.vishnuv.realitycheck.ui.home.stageDescription
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import dev.vishnuv.realitycheck.ui.theme.ThemeMirror
import dev.vishnuv.realitycheck.ui.theme.darkFor
import dev.vishnuv.realitycheck.ui.theme.systemDark
import dev.vishnuv.realitycheck.ui.theme.windowBackground
import dev.vishnuv.realitycheck.ui.theme.isDark
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import dev.vishnuv.realitycheck.stats.BLOCK_SCREEN
import dev.vishnuv.realitycheck.stats.Stats

// What the block screen shows: today's count against the limit, read once when it opens. It stays as it was,
// so the stage never takes a hit while the screen is up. [design] is the app's own design, else the shared one;
// null shows the pet. [photo] is its background picture, decoded at screen size. [opensLeft] is today's Opens.
data class BlockData(
    val app: String,
    val count: Int,
    val limit: Int,
    val ref: SceneRef,
    val framesShown: Int?,
    val edition: Int,
    val design: BlockDesign? = null,
    val photo: ImageBitmap? = null,
    val opensLeft: Int = 0,
    // The picked scene's name, as the home names it
    val sceneName: String = SceneChoice.CAT.label,
)

@HiltViewModel
class BlockViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val reelDays: ReelDayDao,
    private val settings: SettingsRepository,
    private val store: PackStore,
    private val screens: BlockScreens,
    // Lazy, so its preferences are first read on IO in load, not on the main thread here
    private val grace: dagger.Lazy<LimitGrace>,
) : ViewModel() {
    // null until DataStore has answered, so the first frame isn't drawn in a theme the user didn't pick
    val themeMode = settings.themeMode.map<ThemeMode, ThemeMode?> { it }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _data = MutableStateFlow<BlockData?>(null)
    val data = _data.asStateFlow()

    // Reads once; a rotation asks again and keeps the first answer. A preview always offers Open, as the editor's ghosts do.
    fun load(packageName: String, preview: Boolean) {
        if (_data.value != null) return
        viewModelScope.launch {
            // If any read fails the screen still shows, with the cat and no hits, so Close and Change the limit are there
            val app = withContext(Dispatchers.IO) { labelOf(packageName) }
            val base = try {
                val count = withContext(Dispatchers.IO) { reelDays.totalNow(LocalDate.now().toString()) }
                val limit = settings.dailyLimit.first()
                val picked = settings.picked.first()
                BlockData(app, count, limit, picked.ref, picked.framesShown, picked.edition)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                BlockData(app, 0, 1, SceneRef.DEFAULT, null, 0)
            }
            val loaded = withContext(Dispatchers.IO) {
                val (design, photo) = readDesign(packageName)
                val opensLeft = if (preview) OPENS_PER_DAY else runCatching { grace.get().opensLeft(packageName) }.getOrDefault(0)
                base.copy(design = design, photo = photo, opensLeft = opensLeft, sceneName = nameOf(base.ref))
            }
            if (_data.value == null) _data.value = loaded
        }
    }

    // A broken pack plays the cat, so a failed read names the cat
    private fun nameOf(ref: SceneRef): String = try {
        val packs = if (ref is SceneRef.Installed) store.list() else emptyList()
        val labs = if (ref is SceneRef.Lab) Scenes.labScenes(context) else emptyList()
        sceneName(ref, packs, true, labs)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        SceneChoice.CAT.label
    }

    /** Uses one of today's Opens; false when none is left. */
    fun open(packageName: String): Boolean = grace.get().open(packageName)

    // The scene the way the home's stage prepares it
    suspend fun prepare(ref: SceneRef, framesShown: Int?, sizePx: Int): PreparedScene? = try {
        withContext(Dispatchers.IO) { Scenes.prepare(context, ref, sizePx, store, framesShown) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    // The own design, else the shared one. A photo that won't decode leaves the background a colour, as a missing one does.
    private fun readDesign(packageName: String): Pair<BlockDesign?, ImageBitmap?> {
        val loaded = try {
            screens.resolve(packageName)
        } catch (e: Exception) {
            null
        } ?: return null to null
        val file = loaded.photo ?: return loaded.design to null
        val photo = decodePhoto(file)
            ?: return loaded.design.copy(background = Background.Colour(PALETTE[0])) to null
        return loaded.design to photo
    }

    // At the screen's size, whichever way the phone is turned: a rotation keeps the first answer
    private fun decodePhoto(file: File): ImageBitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val screen = context.resources.displayMetrics
        val options = BitmapFactory.Options().apply {
            inSampleSize = photoSampleSize(bounds.outWidth, bounds.outHeight, maxOf(screen.widthPixels, screen.heightPixels))
        }
        BitmapFactory.decodeFile(file.path, options)?.asImageBitmap()
    } catch (e: Exception) {
        null
    } catch (e: OutOfMemoryError) {
        null
    }

    private fun labelOf(packageName: String): String = try {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    } catch (e: PackageManager.NameNotFoundException) {
        packageName
    }
}

/**
 * The inSampleSize for a photo [width] x [height] drawn cropped to fill a screen whose long side is [needPx]: the
 * largest power of two that still leaves both sides at least [needPx], so the picture covers the screen either way up
 * without being scaled up.
 */
internal fun photoSampleSize(width: Int, height: Int, needPx: Int): Int {
    var sample = 1
    while (width / (sample * 2) >= needPx && height / (sample * 2) >= needPx) sample *= 2
    return sample
}

// Shown over an app whose daily time is up. It always offers the way back to the limit; nothing here locks anyone out.
// In preview (the limit sheet's "See the block screen full size") nothing is blocked: Close, Back and Open just finish.
@AndroidEntryPoint
class BlockActivity : ComponentActivity() {
    private val model: BlockViewModel by viewModels()
    private var preview = false
    private var opening = false

    override fun onCreate(savedInstanceState: Bundle?) {
        // The stored theme is read from its mirror (no blocking), so the bars and the window are right before Compose draws
        val startDark = ThemeMirror.read(this).darkFor(systemDark(resources.configuration))
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { startDark },
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { startDark },
        )
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawable(ColorDrawable(windowBackground(startDark)))
        val packageName = intent.getStringExtra(EXTRA_PACKAGE)
        val usedMs = intent.getLongExtra(EXTRA_USED_MS, -1L)
        val limitMinutes = intent.getIntExtra(EXTRA_LIMIT_MIN, -1)
        preview = intent.getBooleanExtra(EXTRA_PREVIEW, false)
        if (packageName.isNullOrEmpty() || usedMs < 0L || limitMinutes <= 0) {
            finish()
            return
        }
        model.load(packageName, preview)
        if (!preview) silenceBlockedApp()
        // Not the editor's preview, and once per block (not again after a rotation)
        if (!preview && savedInstanceState == null) Stats.screen(BLOCK_SCREEN, "BlockActivity")
        val still = animationsOff()
        setContent {
            // Nothing is composed until the stored theme has arrived, or a forced Light or Dark would flash the phone's
            val storedMode by model.themeMode.collectAsStateWithLifecycle()
            val mode = storedMode ?: return@setContent
            val dark = mode.isDark()
            val data by model.data.collectAsStateWithLifecycle()
            // Over a design the bars are light: the design is the user's, and the bottom has the dark scrim
            val overDesign = data?.design != null
            DisposableEffect(dark, overDesign) {
                val style = if (overDesign) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
                onDispose {}
            }
            DoomPetTheme(darkTheme = dark) {
                // Back goes home, never into the blocked app
                BackHandler { close() }
                val shown = data
                if (shown == null) {
                    Box(Modifier.fillMaxSize().background(RcTheme.colors.background))
                } else {
                    val prepare: suspend (Int) -> PreparedScene? = remember(shown.ref, shown.edition) {
                        { sizePx -> model.prepare(shown.ref, shown.framesShown, sizePx) }
                    }
                    val secondsLeft = if (shown.opensLeft > 0) openCountdown() else 0
                    FadeIn(still) {
                        BlockScreen(
                            app = shown.app,
                            usedMs = usedMs,
                            limitMinutes = limitMinutes,
                            design = shown.design,
                            photo = shown.photo,
                            opensLeft = shown.opensLeft,
                            secondsLeft = secondsLeft,
                            stage = { modifier -> BlockStage(shown, prepare, modifier) },
                            onClose = ::close,
                            onOpen = { openApp(packageName) },
                            onChangeLimit = { changeLimit(packageName) },
                            still = still,
                        )
                    }
                }
            }
        }
    }

    // The blocked app's video or music would play on under this screen. Taking audio focus for good makes a media app
    // pause, and a permanent loss tells it not to resume by itself; the focus is given back when this screen goes.
    private var focus: AudioFocusRequest? = null

    private fun silenceBlockedApp() {
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            .setOnAudioFocusChangeListener { }
            .build()
        val audio = getSystemService(AudioManager::class.java) ?: return
        if (audio.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) focus = request
    }

    override fun onDestroy() {
        focus?.let { getSystemService(AudioManager::class.java)?.abandonAudioFocusRequest(it) }
        focus = null
        super.onDestroy()
    }

    private fun animationsOff(): Boolean =
        Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

    private fun close() = if (preview) finish() else goHome()

    private fun goHome() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    // Runs the app for OPEN_GRACE_MIN; LimitWatch holds off until that ends. A second tap before the screen goes
    // would spend a second Open, so only the first counts.
    private fun openApp(packageName: String) {
        if (preview) {
            finish()
            return
        }
        if (opening || !model.open(packageName)) return
        opening = true
        packageManager.getLaunchIntentForPackage(packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let(::startActivity)
        finish()
    }

    private fun changeLimit(packageName: String) {
        if (preview) {
            finish()
            return
        }
        startActivity(
            Intent(this, MainActivity::class.java)
                .putExtra(EXTRA_OPEN_LIMITS, packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        )
        finish()
    }

    companion object {
        const val EXTRA_PACKAGE = "dev.vishnuv.realitycheck.BLOCK_PACKAGE"
        const val EXTRA_USED_MS = "dev.vishnuv.realitycheck.BLOCK_USED_MS"
        const val EXTRA_LIMIT_MIN = "dev.vishnuv.realitycheck.BLOCK_LIMIT_MIN"
        const val EXTRA_PREVIEW = "dev.vishnuv.realitycheck.BLOCK_PREVIEW"
        const val EXTRA_OPEN_LIMITS = "dev.vishnuv.realitycheck.OPEN_LIMITS"

        fun intent(context: Context, packageName: String, usedMs: Long, limitMinutes: Int, preview: Boolean = false): Intent =
            Intent(context, BlockActivity::class.java)
                .putExtra(EXTRA_PACKAGE, packageName)
                .putExtra(EXTRA_USED_MS, usedMs)
                .putExtra(EXTRA_LIMIT_MIN, limitMinutes)
                .putExtra(EXTRA_PREVIEW, preview)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
    }
}

// Seconds until Open can be pressed: OPEN_WAIT_S down to 0, one tick a second, only while the screen is resumed. It
// starts again at OPEN_WAIT_S after a rotation or a return. At 0 it stops, and nothing redraws after.
@Composable
private fun openCountdown(): Int {
    var left by remember { mutableIntStateOf(OPEN_WAIT_S) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(Unit) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            left = OPEN_WAIT_S
            while (left > 0) {
                delay(1_000L)
                left--
            }
        }
    }
    return left
}

// The screen fades in once, over FADE_MS; instantly with animations off. The fade is a layer alpha, so only the layer redraws.
@Composable
private fun FadeIn(still: Boolean, content: @Composable () -> Unit) {
    val alpha = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { if (!still) alpha.animateTo(1f, tween(FADE_MS, easing = BlockEase)) }
    Box(Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha.value }) { content() }
}

// The picked scene at today's count, still. The pet is PET_DP across, or smaller where the stage is short
// (landscape); a dead pet lies at the bottom of its box, so it is lifted into the light as the home does.
@Composable
private fun BlockStage(data: BlockData, prepare: suspend (Int) -> PreparedScene?, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        val dead = data.count >= data.limit.coerceAtLeast(1)
        val size = minOf(PET_DP.dp, maxHeight * PET_SHARE)
        val lift = if (dead) size * DEAD_LIFT else 0.dp
        Stage(
            prepare = prepare,
            count = data.count,
            limit = data.limit,
            dead = dead,
            description = stageDescription(Today(data.count, data.limit, data.sceneName, false, endingOf(data.ref))),
            petY = maxHeight / 2 - lift,
            petSize = size,
            modifier = Modifier.fillMaxSize(),
            still = true,
        )
    }
}

/**
 * The block screen. With a [design] it fills the screen as designed, with a scrim and the buttons at the
 * [BlockLayout] places; without one it is the pet stage, the app's name and its time. Open shows while [opensLeft]
 * is above 0 and can be pressed once [secondsLeft] reaches 0.
 */
@Composable
fun BlockScreen(
    app: String,
    usedMs: Long,
    limitMinutes: Int,
    design: BlockDesign?,
    photo: ImageBitmap?,
    opensLeft: Int,
    secondsLeft: Int,
    stage: @Composable (Modifier) -> Unit,
    onClose: () -> Unit,
    onOpen: () -> Unit,
    onChangeLimit: () -> Unit,
    still: Boolean = false,
) {
    val open: (@Composable (Modifier, Boolean) -> Unit)? = if (opensLeft > 0) {
        { modifier, overDesign ->
            OpenPill(openLabel(secondsLeft, last = opensLeft == 1), secondsLeft <= 0, overDesign, still, onOpen, modifier)
        }
    } else {
        null
    }
    if (design != null) {
        DesignedBlock(app, design, photo, open, onClose, onChangeLimit)
    } else {
        PetBlock(app, usedMs, limitMinutes, stage, open, onClose, onChangeLimit)
    }
}

// Full bleed, exactly as designed. The screen reader reads the design's layers top to bottom, then the buttons.
@Composable
private fun DesignedBlock(
    app: String,
    design: BlockDesign,
    photo: ImageBitmap?,
    open: (@Composable (Modifier, Boolean) -> Unit)?,
    onClose: () -> Unit,
    onChangeLimit: () -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        DesignCanvas(design, photo, Modifier.fillMaxSize())
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(BlockLayout.ScrimFraction)
                .background(Brush.verticalGradient(listOf(ComposeColor.Transparent, ComposeColor.Black.copy(alpha = BlockLayout.ScrimAlpha)))),
        )
        // Stacked up from the bottom, so the places are BlockLayout's; a large font grows the buttons upward
        val closeGap = BlockLayout.CloseBottom - BlockLayout.OpenBottom - BlockLayout.OpenHeight
        val openGap = BlockLayout.OpenBottom - BlockLayout.ChangeLimitBottom - BlockLayout.ChangeLimitHeight
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .widthIn(max = RcDimens.MaxContentWidth)
                .fillMaxWidth()
                .padding(horizontal = BlockLayout.ButtonSideInset)
                .padding(bottom = BlockLayout.ChangeLimitBottom),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            RcAccentButton(stringResource(R.string.block_editor_close_2, app), onClose, Modifier.fillMaxWidth().heightIn(min = BlockLayout.CloseHeight).clip(CircleShape), maxLines = 2)
            // With no Opens left the slot stays empty, so Close sits where the editor's ghost shows it
            Spacer(Modifier.height(closeGap))
            if (open != null) open(Modifier.fillMaxWidth().heightIn(min = BlockLayout.OpenHeight), true)
            else Spacer(Modifier.height(BlockLayout.OpenHeight))
            Spacer(Modifier.height(openGap))
            RcTextAction(
                stringResource(R.string.block_editor_change_the_limit),
                onChangeLimit,
                Modifier.fillMaxWidth().height(BlockLayout.ChangeLimitHeight),
                color = ComposeColor.White.copy(alpha = CHANGE_ALPHA),
            )
        }
    }
}

// No design: today's pet stage, the app's name and its time, then the buttons
@Composable
private fun PetBlock(
    app: String,
    usedMs: Long,
    limitMinutes: Int,
    stage: @Composable (Modifier) -> Unit,
    open: (@Composable (Modifier, Boolean) -> Unit)?,
    onClose: () -> Unit,
    onChangeLimit: () -> Unit,
) {
    val c = RcTheme.colors
    BoxWithConstraints(Modifier.fillMaxSize().background(c.background)) {
        val stageHeight = maxHeight * STAGE_SHARE
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            stage(Modifier.fillMaxWidth().height(stageHeight))
            Column(
                Modifier.rcContentWidth().padding(horizontal = RcDimens.ScreenPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(20.dp))
                Text(
                    app,
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium,
                    color = c.textPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    blockLine(usedMs, limitMinutes),
                    style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                    color = c.textSecondary,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(24.dp))
                RcAccentButton(stringResource(R.string.block_editor_close_2, app), onClose, Modifier.fillMaxWidth(), maxLines = 2)
                if (open != null) {
                    Spacer(Modifier.height(RcDimens.ItemGap))
                    open(Modifier.fillMaxWidth().heightIn(min = BlockLayout.OpenHeight), false)
                }
                Spacer(Modifier.height(4.dp))
                RcTextAction(stringResource(R.string.block_editor_change_the_limit), onChangeLimit, Modifier.fillMaxWidth(), color = c.textSecondary)
                Spacer(Modifier.height(RcDimens.SectionGap))
            }
        }
    }
}

// Open anyway: an outlined pill, dimmer and not pressable while it counts down. Over a design it is white on a light
// shade and fully round; on the pet screen it takes the theme's ink and the buttons' corners. The label is a polite
// live region, so a screen reader hears the count and then that it is ready.
@Composable
private fun OpenPill(label: String, ready: Boolean, overDesign: Boolean, still: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val c = RcTheme.colors
    val ink = if (overDesign) ComposeColor.White else c.textPrimary
    val textTarget = when {
        ready -> ink
        overDesign -> ComposeColor.White.copy(alpha = 0.62f)
        else -> c.textSecondary
    }
    val edgeTarget = when {
        ready && overDesign -> ComposeColor.White.copy(alpha = 0.9f)
        ready -> c.textPrimary
        overDesign -> ComposeColor.White.copy(alpha = 0.38f)
        else -> c.textTertiary
    }
    val spec = if (still) snap() else tween<ComposeColor>(PILL_FADE_MS, easing = BlockEase)
    val text by animateColorAsState(textTarget, spec, label = "open text")
    val edge by animateColorAsState(edgeTarget, spec, label = "open edge")
    val shape = if (overDesign) CircleShape else RoundedCornerShape(RcDimens.ButtonRadius)
    val press = rememberRcPress()
    Box(
        modifier
            .rcPressScale(press)
            .clip(shape)
            .background(if (overDesign) ComposeColor.Black.copy(alpha = 0.22f) else ComposeColor.Transparent)
            .border(1.5.dp, edge, shape)
            .rcClickable(press, enabled = ready, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = label
                liveRegion = LiveRegionMode.Polite
                if (!ready) disabled()
            }
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
            color = text,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private const val STAGE_SHARE = 0.52f
private const val PET_DP = 200
private const val PET_SHARE = 0.8f
private const val DEAD_LIFT = 0.1f
private const val FADE_MS = 200
private const val PILL_FADE_MS = 150
private const val CHANGE_ALPHA = 0.92f
private val BlockEase = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

private val SampleDesign = BlockDesign(
    aspect = 390f / 844f,
    background = Background.Colour(0xFF243640.toInt()),
    layers = listOf(
        TextLayer("a", "Put it down.", 0xFFFFEA00.toInt(), DesignFont.IMPACT, Pill.NONE, Align.CENTER, 0.5f, 0.25f, 1.75f, -4f),
        TextLayer("b", "You said 45 minutes.", 0xFF00E5FF.toInt(), DesignFont.SERIF, Pill.TRANSLUCENT, Align.CENTER, 0.5f, 0.42f, 1f, 0f),
        TextLayer("c", "Past you, 9 am", 0xFFFF4081.toInt(), DesignFont.SCRIPT, Pill.NONE, Align.CENTER, 0.6f, 0.53f, 1.05f, -7f),
    ),
)

@Composable
private fun PreviewBlock(
    dark: Boolean,
    app: String = "Instagram",
    design: BlockDesign? = null,
    secondsLeft: Int = OPEN_WAIT_S,
    opensLeft: Int = OPENS_PER_DAY,
) = DoomPetTheme(darkTheme = dark) {
    BlockScreen(
        app = app,
        usedMs = 47 * 60_000L,
        limitMinutes = 45,
        design = design,
        photo = null,
        opensLeft = opensLeft,
        secondsLeft = secondsLeft,
        stage = { Box(it) },
        onClose = {},
        onOpen = {},
        onChangeLimit = {},
        still = true,
    )
}

@Preview(name = "Block, design, light", widthDp = 390, heightDp = 844)
@Composable
private fun BlockDesignLight() = PreviewBlock(dark = false, design = SampleDesign)

@Preview(name = "Block, design, dark", widthDp = 390, heightDp = 844)
@Composable
private fun BlockDesignDark() = PreviewBlock(dark = true, design = SampleDesign)

@Preview(name = "Block, pet, light", widthDp = 390, heightDp = 844)
@Composable
private fun BlockLight() = PreviewBlock(dark = false)

@Preview(name = "Block, pet, dark", widthDp = 390, heightDp = 844)
@Composable
private fun BlockDark() = PreviewBlock(dark = true)

@Preview(name = "Block, counting at 3", widthDp = 390, heightDp = 844)
@Composable
private fun BlockCounting() = PreviewBlock(dark = true, design = SampleDesign, secondsLeft = 3)

@Preview(name = "Block, ready", widthDp = 390, heightDp = 844)
@Composable
private fun BlockReady() = PreviewBlock(dark = true, design = SampleDesign, secondsLeft = 0)

@Preview(name = "Block, pet, ready, last open", widthDp = 390, heightDp = 844)
@Composable
private fun BlockReadyLast() = PreviewBlock(dark = false, secondsLeft = 0, opensLeft = 1)

@Preview(name = "Block, no opens left", widthDp = 390, heightDp = 844)
@Composable
private fun BlockNoOpens() = PreviewBlock(dark = true, design = SampleDesign, opensLeft = 0)

@Preview(name = "Block, long name, big font", widthDp = 360, heightDp = 640, fontScale = 2f)
@Composable
private fun BlockLongName() = PreviewBlock(dark = true, app = "A very long app name that keeps going and going")

@Preview(name = "Block, design, big font", widthDp = 360, heightDp = 640, fontScale = 2f)
@Composable
private fun BlockDesignBigFont() = PreviewBlock(dark = false, design = SampleDesign, app = "A very long app name that keeps going")

@Preview(name = "Block, landscape", widthDp = 844, heightDp = 390)
@Composable
private fun BlockLandscape() = PreviewBlock(dark = false)

@Preview(name = "Block, design, landscape", widthDp = 844, heightDp = 390)
@Composable
private fun BlockDesignLandscape() = PreviewBlock(dark = true, design = SampleDesign)
