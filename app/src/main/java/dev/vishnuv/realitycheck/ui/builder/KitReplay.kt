package dev.vishnuv.realitycheck.ui.builder

import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.R
import androidx.compose.ui.res.stringResource
import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import dev.vishnuv.realitycheck.scene.frames.Clip
import dev.vishnuv.realitycheck.scene.frames.ParsedScene
import dev.vishnuv.realitycheck.scene.frames.parseScene
import dev.vishnuv.realitycheck.ui.market.rememberAnimationsOn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// The trip a Scene Kit scene makes, played once with the kit's real snowman: the line goes into a terminal, the
// frames get drawn and checked, the file lands on a phone, and the next reel hits it. Times are the options site's
// (.agent/scene-kit-guide, option C). It plays once and holds; leaving the screen mid-way jumps to the end, and with
// animations off in system settings it only ever shows the end.

// The three parts, for the numbered rows under the card
const val KIT_PARTS = 3
private val PART_MS = intArrayOf(2400, 3600, 5200)

// The snowman, shipped in assets/scenekit/snowman, decoded at half size (192 px): 14 frames, about 2 MB
class KitScene(val frames: List<ImageBitmap>, val clips: Map<String, Clip>)

internal suspend fun loadKitScene(context: Context): KitScene? = withContext(Dispatchers.IO) {
    runCatching {
        val dir = "scenekit/snowman"
        val text = context.assets.open("$dir/scene.json").use { it.readBytes().decodeToString() }
        val scene = (parseScene(text) as? ParsedScene.Ok)?.scene ?: return@runCatching null
        val options = BitmapFactory.Options().apply { inSampleSize = 2 }
        val frames = scene.frames.map { name ->
            context.assets.open("$dir/$name").use { BitmapFactory.decodeStream(it, null, options) }!!.asImageBitmap()
        }
        KitScene(frames, scene.clips)
    }.getOrNull()
}

// Where the replay is, and how the screen asks it to play a part again
@Stable
class KitReplayState {
    var part by mutableIntStateOf(0)
        internal set
    internal var from by mutableIntStateOf(0)
    internal var run by mutableIntStateOf(0)
    internal var finished by mutableStateOf(false)

    internal var typed by mutableStateOf("")
    internal var installed by mutableStateOf(false)
    internal var drawn by mutableIntStateOf(0)
    internal var checked by mutableStateOf(false)
    internal var fileShown by mutableStateOf(false)
    internal var widgetFrame by mutableStateOf<Int?>(null)
    internal var ballOn by mutableStateOf(false)
    internal var counted by mutableStateOf(false)
    internal val bars = List(KIT_PARTS) { Animatable(0f) }
    internal val termFade = Animatable(0f)
    internal val phoneIn = Animatable(0f)
    internal val fileFly = Animatable(0f)
    internal val drop = Animatable(1f)
    internal val feedNext = Animatable(0f)
    internal val ball = Animatable(0f)

    fun playFrom(part: Int) {
        from = part.coerceIn(0, KIT_PARTS - 1)
        finished = false
        run++
    }
}

@Composable
fun rememberKitReplay(): KitReplayState = remember { KitReplayState() }

// The made-up run in the terminal. It must stay true to what the kit does.
internal fun kitCommand(tool: KitTool) = str(R.string.kit_replay_make_a_doompet_scene_a, tool.command)
private val KIT_INSTALLED: String get() = str(R.string.kit_replay_installed_looks_good_cartoon_14)
private const val KIT_CHECKED = "✓ Checked the way your phone checks"

@Composable
fun KitReplay(replay: KitReplayState, tool: KitTool, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scene by produceState<KitScene?>(null) { value = loadKitScene(context) }
    val animationsOn = rememberAnimationsOn()
    val resumed by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val moving = animationsOn && resumed.isAtLeast(Lifecycle.State.RESUMED)
    val command by rememberUpdatedState(kitCommand(tool))
    val s = scene

    // A pause restarts this without motion, so a run cut short ends where it would have, and doesn't play again
    LaunchedEffect(replay.run, moving, s) {
        if (s == null || replay.finished) return@LaunchedEffect
        replay.play(s, command, moving)
        replay.finished = true
    }
    ReplayCard(replay, s, modifier)
}

private suspend fun KitReplayState.play(scene: KitScene, command: String, moving: Boolean) = coroutineScope {
    suspend fun wait(ms: Long) { if (moving) delay(ms) }
    suspend fun Animatable<Float, AnimationVector1D>.to(v: Float, ms: Int, easing: Easing = Standard) {
        if (moving) animateTo(v, tween(ms, easing = easing)) else snapTo(v)
    }
    fun mark(p: Int) {
        part = p
        bars.forEachIndexed { i, bar ->
            launch {
                when {
                    i < p -> bar.snapTo(1f)
                    i > p -> bar.snapTo(0f)
                    moving -> { bar.snapTo(0f); bar.animateTo(1f, tween(PART_MS[i], easing = LinearEasing)) }
                    else -> bar.snapTo(1f)
                }
            }
        }
    }
    val start = if (moving) from else 0
    // The state each part starts from
    typed = if (start > 0) command else ""
    installed = start > 1
    drawn = if (start > 1) scene.frames.size else 0
    checked = start > 1
    fileShown = start > 1
    widgetFrame = null
    ballOn = false
    counted = false
    termFade.snapTo(0f); phoneIn.snapTo(0f); fileFly.snapTo(0f); drop.snapTo(1f); feedNext.snapTo(0f); ball.snapTo(0f)

    if (start <= 0) {
        mark(0)
        if (moving) {
            for (i in 0..command.length step 2) {
                typed = command.take(i)
                delay(26)
            }
        }
        typed = command
        wait(450)
    }
    if (start <= 1) {
        mark(1)
        installed = true
        wait(500)
        for (i in 1..scene.frames.size) {
            drawn = i
            wait(120)
        }
        checked = true
        wait(420)
        fileShown = true
        wait(500)
    }
    mark(2)
    launch { termFade.to(1f, 420) }
    phoneIn.to(1f, 460)
    fileFly.to(1f, 560, CubicBezierEasing(0.3f, 0f, 0.2f, 1f))
    fileShown = false
    widgetFrame = 0
    drop.snapTo(0f)
    if (moving) drop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow)) else drop.snapTo(1f)
    wait(520)
    // The next reel: the feed moves and a snowball lands on the widget
    launch { feedNext.to(1f, 360) }
    ballOn = true
    ball.to(1f, 420, CubicBezierEasing(0.45f, 0.05f, 0.75f, 0.6f))
    ballOn = false
    counted = true
    if (moving) {
        for (name in listOf("hit0", "calm0")) {
            val clip = scene.clips[name] ?: continue
            for (f in clip.frames) {
                widgetFrame = f
                delay((1000 / clip.fps).toLong())
            }
        }
    }
    widgetFrame = 0
}

private val Standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)

private val TermBg = Color(0xFF161618)
private val TermText = Color(0xFFE8E8EA)
private val TermQuiet = Color(0xFF8E8E93)
private val TermGood = Color(0xFF8FD694)
private val TermTile = Color(0xFF232327)
private val CardHeight = 306.dp
private val PhoneWidth = 170.dp
private val PhoneHeight = 280.dp
private val WidgetSize = 62.dp
private val WidgetX = 8.dp
private val WidgetY = 28.dp

@Composable
private fun ReplayCard(replay: KitReplayState, scene: KitScene?, modifier: Modifier) {
    val mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(CardHeight)
            .clip(RoundedCornerShape(26.dp))
            .background(TermBg)
            .semantics { contentDescription = str(R.string.kit_replay_a_replay_a_line_goes) },
    ) {
        val width = maxWidth
        // The bars, one per part; a tap plays that part again
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            replay.bars.forEachIndexed { i, bar ->
                Box(
                    Modifier
                        .weight(1f)
                        .height(24.dp)
                        .clickable(role = Role.Button) { replay.playFrom(i) }
                        .clearAndSetSemantics { contentDescription = str(R.string.kit_replay_play_part, i + 1) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color(0xFF3A3A3F))) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(bar.value).background(Color(0xFFF2F2F3)))
                    }
                }
            }
        }

        Column(
            Modifier
                .padding(start = 16.dp, end = 16.dp, top = 36.dp)
                .graphicsLayer {
                    alpha = 1f - 0.78f * replay.termFade.value
                    translationY = -14.dp.toPx() * replay.termFade.value
                },
        ) {
            Text(replay.typed, style = mono, color = TermText)
            if (replay.installed) Text(KIT_INSTALLED, style = mono, color = TermQuiet)
            if (replay.installed && scene != null) FrameGrid(scene, replay.drawn)
            if (replay.checked) Text(KIT_CHECKED, style = mono, color = TermGood)
        }

        // The phone's top left inside the card, and where the widget sits on it
        val phoneX = width / 2 - PhoneWidth / 2
        val phoneY = CardHeight + 8.dp - PhoneHeight
        // The lambda form reads the animation in layout, so the slide in doesn't recompose the card every frame
        MiniPhone(
            replay,
            scene,
            Modifier.offset { IntOffset(phoneX.roundToPx(), (phoneY + PhoneHeight * 1.1f * (1f - replay.phoneIn.value)).roundToPx()) },
        )

        if (replay.fileShown) {
            // Along a curve from the terminal into the phone, shrinking as it lands
            val t = replay.fileFly.value
            val fromX = 16.dp
            val fromY = CardHeight - 48.dp
            val toX = phoneX + PhoneWidth * 0.25f
            val toY = phoneY + 50.dp
            val ctrlX = lerp(fromX, toX, 0.3f)
            val ctrlY = fromY - 30.dp
            FileChip(
                Modifier
                    .offset(x = bezier(fromX, ctrlX, toX, t), y = bezier(fromY, ctrlY, toY, t))
                    .graphicsLayer {
                        val k = 1f - 0.7f * t
                        scaleX = k
                        scaleY = k
                        alpha = if (t < 0.55f) 1f else 1f - (t - 0.55f) / 0.45f
                    },
            )
        }

        if (replay.finished) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 30.dp, end = 8.dp)
                    .size(48.dp)
                    .clickable(role = Role.Button) { replay.playFrom(0) }
                    .clearAndSetSemantics { contentDescription = str(R.string.kit_replay_play_again) },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF2C2C30)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Replay, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
                }
            }
        }
    }
}

private fun bezier(a: Dp, c: Dp, b: Dp, t: Float): Dp = a * ((1 - t) * (1 - t)) + c * (2 * (1 - t) * t) + b * (t * t)

// Each frame pops in as if just drawn
@Composable
private fun FrameGrid(scene: KitScene, drawn: Int) {
    val columns = 7
    Column(Modifier.padding(vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        scene.frames.indices.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                for (i in 0 until columns) {
                    Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(8.dp)).background(TermTile)) {
                        val f = row.getOrNull(i) ?: return@Box
                        val shown by animateFloatAsState(
                            if (f < drawn) 1f else 0f,
                            spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium),
                            label = "frame",
                        )
                        Image(
                            scene.frames[f],
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize().graphicsLayer {
                                val k = 0.6f + 0.4f * shown
                                scaleX = k
                                scaleY = k
                                alpha = shown.coerceIn(0f, 1f)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FileChip(modifier: Modifier) {
    Row(
        modifier.height(34.dp).clip(RoundedCornerShape(11.dp)).background(Color(0xFFF2F2F3)).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(Icons.Outlined.InsertDriveFile, contentDescription = null, tint = Color(0xFF1C1C1E), modifier = Modifier.size(15.dp))
        Text("snowman.doompet", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1C1C1E))
    }
}

private val ReelOne = Brush.linearGradient(listOf(Color(0xFF4B3A6B), Color(0xFFB0566A), Color(0xFFE8A15C)))
private val ReelTwo = Brush.linearGradient(listOf(Color(0xFF123A4A), Color(0xFF1F6F6B), Color(0xFF9CCF8F)))

// A phone on a reel, with the scene at widget size in its corner
@Composable
private fun MiniPhone(replay: KitReplayState, scene: KitScene?, modifier: Modifier) {
    val shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
    Box(
        modifier
            .size(PhoneWidth, PhoneHeight)
            .border(4.dp, Color(0xFF2B2B2F), shape)
            .clip(shape),
    ) {
        // Two reels stacked; the box shows one, so the column may be taller than it
        Column(
            Modifier
                .wrapContentHeight(Alignment.Top, unbounded = true)
                .graphicsLayer { translationY = -PhoneHeight.toPx() * replay.feedNext.value },
        ) {
            ReelPage(ReelOne)
            ReelPage(ReelTwo)
        }
        val frame = replay.widgetFrame
        if (scene != null && frame != null) {
            Image(
                scene.frames[frame],
                contentDescription = null,
                modifier = Modifier
                    .offset(WidgetX, WidgetY)
                    .size(WidgetSize)
                    .graphicsLayer {
                        val d = replay.drop.value
                        translationY = -30.dp.toPx() * (1f - d)
                        scaleX = 0.8f + 0.2f * d
                        scaleY = 0.8f + 0.2f * d
                        alpha = (d * 1.6f).coerceIn(0f, 1f)
                    },
            )
        }
        val snowball = scene?.clips?.get("snowball")?.frames?.firstOrNull()
        if (replay.ballOn && scene != null && snowball != null) {
            val t = replay.ball.value
            Image(
                scene.frames[snowball],
                contentDescription = null,
                modifier = Modifier
                    .offset(x = lerp(PhoneWidth, WidgetX + 26.dp, t), y = lerp(0.dp, WidgetY + 26.dp, t))
                    .size(14.dp),
            )
        }
        if (replay.counted) {
            Text(
                stringResource(R.string.kit_replay_1_reel),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 10.dp, bottom = 20.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.35f))
                    .padding(horizontal = 9.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun ReelPage(brush: Brush) {
    Box(Modifier.size(PhoneWidth, PhoneHeight).background(brush)) {
        Column(
            Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 58.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            repeat(3) { Box(Modifier.size(15.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.8f))) }
        }
        Column(Modifier.align(Alignment.BottomStart).padding(start = 10.dp, bottom = 44.dp).width(110.dp)) {
            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.8f)))
            Box(Modifier.padding(top = 5.dp).fillMaxWidth(0.66f).height(6.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.55f)))
        }
    }
}
