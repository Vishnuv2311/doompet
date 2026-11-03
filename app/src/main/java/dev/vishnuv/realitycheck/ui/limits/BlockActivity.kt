package dev.vishnuv.realitycheck.ui.limits

import android.content.Context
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
import dev.vishnuv.realitycheck.overlay.Scenes
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.ui.MainActivity
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcAccentButton
import dev.vishnuv.realitycheck.ui.components.RcSecondaryButton
import dev.vishnuv.realitycheck.ui.components.rcContentWidth
import dev.vishnuv.realitycheck.ui.home.Stage
import dev.vishnuv.realitycheck.ui.home.Today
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

// What the block screen shows: today's count against the limit, read once when it opens. It stays as it was,
// so the stage never takes a hit while the screen is up.
data class BlockData(val app: String, val count: Int, val limit: Int, val ref: SceneRef, val framesShown: Int?, val edition: Int)

@HiltViewModel
class BlockViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val reelDays: ReelDayDao,
    private val settings: SettingsRepository,
    private val store: PackStore,
) : ViewModel() {
    // null until DataStore has answered, so the first frame isn't drawn in a theme the user didn't pick
    val themeMode = settings.themeMode.map<ThemeMode, ThemeMode?> { it }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _data = MutableStateFlow<BlockData?>(null)
    val data = _data.asStateFlow()

    // Reads once; a rotation asks again and keeps the first answer
    fun load(packageName: String) {
        if (_data.value != null) return
        viewModelScope.launch {
            // If any read fails the screen still shows, with the cat and no hits, so Close and Change the limit are there
            val app = withContext(Dispatchers.IO) { labelOf(packageName) }
            val loaded = try {
                val count = withContext(Dispatchers.IO) { reelDays.totalNow(LocalDate.now().toString()) }
                val limit = settings.dailyLimit.first()
                val picked = settings.picked.first()
                BlockData(app, count, limit, picked.ref, picked.framesShown, picked.edition)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                BlockData(app, 0, 1, SceneRef.DEFAULT, null, 0)
            }
            if (_data.value == null) _data.value = loaded
        }
    }

    // The scene the way the home's stage prepares it
    suspend fun prepare(ref: SceneRef, framesShown: Int?, sizePx: Int): PreparedScene? = try {
        withContext(Dispatchers.IO) { Scenes.prepare(context, ref, sizePx, store, framesShown) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private fun labelOf(packageName: String): String = try {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    } catch (e: PackageManager.NameNotFoundException) {
        packageName
    }
}

// Shown over an app whose daily time is up. It always offers the way back to the limit; nothing here locks anyone out.
@AndroidEntryPoint
class BlockActivity : ComponentActivity() {
    private val model: BlockViewModel by viewModels()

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
        if (packageName.isNullOrEmpty() || usedMs < 0L || limitMinutes <= 0) {
            finish()
            return
        }
        model.load(packageName)
        silenceBlockedApp()
        setContent {
            // Nothing is composed until the stored theme has arrived, or a forced Light or Dark would flash the phone's
            val storedMode by model.themeMode.collectAsStateWithLifecycle()
            val mode = storedMode ?: return@setContent
            val dark = mode.isDark()
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
                onDispose {}
            }
            DoomPetTheme(darkTheme = dark) {
                // Back goes home, never into the blocked app
                BackHandler { goHome() }
                val data by model.data.collectAsStateWithLifecycle()
                val shown = data
                if (shown == null) {
                    Box(Modifier.fillMaxSize().background(RcTheme.colors.background))
                } else {
                    val prepare: suspend (Int) -> PreparedScene? = remember(shown.ref, shown.edition) {
                        { sizePx -> model.prepare(shown.ref, shown.framesShown, sizePx) }
                    }
                    BlockScreen(
                        app = shown.app,
                        usedMs = usedMs,
                        limitMinutes = limitMinutes,
                        stage = { modifier -> BlockStage(shown, prepare, modifier) },
                        onClose = ::goHome,
                        onChangeLimit = { changeLimit(packageName) },
                    )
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

    private fun goHome() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    private fun changeLimit(packageName: String) {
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
        const val EXTRA_OPEN_LIMITS = "dev.vishnuv.realitycheck.OPEN_LIMITS"

        fun intent(context: Context, packageName: String, usedMs: Long, limitMinutes: Int): Intent =
            Intent(context, BlockActivity::class.java)
                .putExtra(EXTRA_PACKAGE, packageName)
                .putExtra(EXTRA_USED_MS, usedMs)
                .putExtra(EXTRA_LIMIT_MIN, limitMinutes)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
    }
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
            description = stageDescription(Today(data.count, data.limit, PET_NAME, false)),
            petY = maxHeight / 2 - lift,
            petSize = size,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
fun BlockScreen(
    app: String,
    usedMs: Long,
    limitMinutes: Int,
    stage: @Composable (Modifier) -> Unit,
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
                RcAccentButton("Close $app", onClose, Modifier.fillMaxWidth(), maxLines = 2)
                Spacer(Modifier.height(RcDimens.ItemGap))
                RcSecondaryButton("Change the limit", onChangeLimit, Modifier.fillMaxWidth())
                Spacer(Modifier.height(RcDimens.SectionGap))
            }
        }
    }
}

private const val STAGE_SHARE = 0.52f
private const val PET_DP = 200
private const val PET_SHARE = 0.8f
private const val DEAD_LIFT = 0.1f
private const val PET_NAME = "Pet"

@Composable
private fun PreviewBlock(dark: Boolean, app: String = "Instagram") = DoomPetTheme(darkTheme = dark) {
    BlockScreen(
        app = app,
        usedMs = 47 * 60_000L,
        limitMinutes = 45,
        stage = { Box(it) },
        onClose = {},
        onChangeLimit = {},
    )
}

@Preview(name = "Block, light", widthDp = 390, heightDp = 844)
@Composable
private fun BlockLight() = PreviewBlock(dark = false)

@Preview(name = "Block, dark", widthDp = 390, heightDp = 844)
@Composable
private fun BlockDark() = PreviewBlock(dark = true)

@Preview(name = "Block, long name, big font", widthDp = 360, heightDp = 640, fontScale = 2f)
@Composable
private fun BlockLongName() = PreviewBlock(dark = true, app = "A very long app name that keeps going and going")

@Preview(name = "Block, landscape", widthDp = 844, heightDp = 390)
@Composable
private fun BlockLandscape() = PreviewBlock(dark = false)
