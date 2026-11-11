package dev.vishnuv.realitycheck.ui.onboarding

import dev.vishnuv.realitycheck.R
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.overlay.SceneChoice
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.scene.BUMP_PEAK
import dev.vishnuv.realitycheck.scene.COUNT_OVERLAP
import dev.vishnuv.realitycheck.scene.ROLL_MS
import dev.vishnuv.realitycheck.scene.VictimSize
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RollingNumber
import dev.vishnuv.realitycheck.ui.home.Stage
import dev.vishnuv.realitycheck.ui.market.rememberAnimationsOn
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlinx.coroutines.delay
import kotlin.math.floor
import kotlin.random.Random

private val TILE_SIZE = 50.dp
private val TILE_ART = 42.dp
// Six tiles and their gaps and margins come to 354 dp, so they fit a 360 dp screen
private val TILE_GAP = 6.dp
private val TILE_EDGE = 12.dp

// The stage takes about half the page, as on the options site; its pretend reel is a card this far in from the sides
private const val STAGE_SHARE = 0.6f
private val STAGE_MIN = 300.dp
private val STAGE_MAX = 580.dp
private val REEL_EDGE = 18.dp
private val REEL_CORNER = 26.dp
// The big pet: its box and where its middle sits down the stage
private val PET_MAX = 270.dp
private const val PET_SHARE = 0.6f
private const val PET_Y_SHARE = 0.45f
// On the reel the pet is the overlay's real size by default, its box this far in from the card's top-left
private val REEL_PET = VictimSize.dp(VictimSize.DEFAULT).dp
private val REEL_PET_LEFT = 14.dp
private val REEL_PET_TOP = 50.dp
private val ReelEasing = CubicBezierEasing(0.3f, 0f, 0f, 1f)
// The overlay's count capsule (overlay/CountView), in widget widths and then in text sizes
private const val COUNT_TEXT = 0.16f
private const val COUNT_CAPSULE = 1.5f
private const val COUNT_SIDE_PAD = 0.6f
private const val MORPH_MS = 420
private const val SLIDE_ANIM_MS = 380

// The show, in ms: the big pet takes a hit, then shrinks into a pretend reel's corner, three reels go by with a hit
// each, and it grows back (owner's pick C, 2026-11-10, options site .agent/onboarding-reel/site)
private const val BIG_HOLD_MS = 1_700L
private const val TO_REEL_MS = 700L
private const val REEL_STEP_MS = 1_900L
// After a page starts to slide, so the shot lands on the new reel
private const val SLIDE_MS = 420L
private const val REEL_HOLD_MS = 1_600L
private const val TO_BIG_MS = 900L
private const val REELS_PER_SHOW = 3

// Second screen: the victims to choose from, and what happens to them. A show runs on its own: the big pet takes a
// hit, then sits in a pretend reel's corner at its real size while reels go by, a hit each. Touching Pet | On a reel
// stops the show; on the reel, reels keep going by. With system animations off it opens on the reel and nothing
// runs. Each newly picked victim starts again uncounted. Throws stop one short of the limit, so the pet is never at
// its end before a single real reel.
@Composable
fun PickScreen(
    picked: SceneRef,
    limit: Int,
    prepare: suspend (Int) -> PreparedScene?,
    onPick: (SceneRef) -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = RcTheme.colors
    val density = LocalDensity.current
    val choice = (picked as? SceneRef.BuiltIn)?.let(SceneChoice::from) ?: SceneChoice.DEFAULT
    val animate = rememberAnimationsOn()
    var throws by rememberSaveable(picked) { mutableIntStateOf(0) }
    var reel by rememberSaveable(picked) { mutableStateOf(!animate) }
    var page by rememberSaveable(picked) { mutableIntStateOf(0) }
    // Until the switch is touched
    var auto by rememberSaveable(picked) { mutableStateOf(animate) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(picked, auto, animate, limit) {
        if (!animate) return@LaunchedEffect
        fun throwOne() { if (canThrow(throws, limit)) throws += 1 }
        suspend fun scrollOne() {
            page += 1
            delay(SLIDE_MS)
            throwOne()
        }
        // Only on screen; coming back starts the show from the big pet
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (auto) {
                if (reel) {
                    reel = false
                    delay(TO_BIG_MS)
                } else {
                    delay(AUTO_THROW_MS)
                }
                while (true) {
                    throwOne()
                    delay(BIG_HOLD_MS)
                    reel = true
                    delay(TO_REEL_MS)
                    repeat(REELS_PER_SHOW) {
                        scrollOne()
                        delay(REEL_STEP_MS - SLIDE_MS)
                    }
                    delay(REEL_HOLD_MS)
                    reel = false
                    delay(TO_BIG_MS)
                }
            } else {
                while (true) {
                    delay(REEL_STEP_MS)
                    if (reel) scrollOne()
                }
            }
        }
    }
    val reelAmount = animateFloatAsState(if (reel) 1f else 0f, if (animate) tween(MORPH_MS, easing = ReelEasing) else snap(), label = "pickReel")
    // The light paints the whole pet layer, so it is on only while the pet is full size: lit while the layer
    // shrinks or grows, it would show as a dark box over the reel
    val lit by remember { derivedStateOf { reelAmount.value == 0f } }
    // Where the stage's slot sits in the page, once it is laid out
    var slotTop by remember { mutableStateOf<Float?>(null) }
    BoxWithConstraints(modifier.fillMaxSize().background(c.stageEdge)) {
        val pageHeight = maxHeight
        val stageHeight = (pageHeight * STAGE_SHARE).coerceIn(STAGE_MIN, STAGE_MAX)
        val petSize = minOf(PET_MAX, stageHeight * PET_SHARE)
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().heightIn(min = pageHeight)) {
                slotTop?.let { top ->
                    val topDp = with(density) { top.toDp() }
                    // The pretend reel, behind the pet: a card that fades in as the pet shrinks onto it
                    PickReel(
                        page = page,
                        animate = animate,
                        modifier = Modifier
                            .offset(y = topDp)
                            .padding(horizontal = REEL_EDGE)
                            .fillMaxWidth()
                            .height(stageHeight)
                            .graphicsLayer { alpha = reelAmount.value }
                            .clip(RoundedCornerShape(REEL_CORNER)),
                    )
                    // The pet over the whole page, so its light fades out with no edge; on the reel it is scaled and
                    // moved into the card's corner, so the scene is never made again
                    val petY = topDp + stageHeight * PET_Y_SHARE
                    PetLayer(
                        picked = picked,
                        prepare = prepare,
                        count = demoCount(throws, limit),
                        limit = limit,
                        light = lit && !reel,
                        petY = petY,
                        petSize = petSize,
                        target = Offset(
                            with(density) { (REEL_EDGE + REEL_PET_LEFT + REEL_PET / 2).toPx() },
                            with(density) { (topDp + REEL_PET_TOP + REEL_PET / 2).toPx() },
                        ),
                        amount = { reelAmount.value },
                        modifier = Modifier.matchParentSize(),
                    )
                    // The count under the pet, where the overlay puts it: its window starts COUNT_OVERLAP of the
                    // widget above the widget's bottom
                    ReelCount(
                        count = demoCount(throws, limit),
                        animate = animate,
                        modifier = Modifier
                            .offset(x = REEL_EDGE + REEL_PET_LEFT, y = topDp + REEL_PET_TOP + REEL_PET * (1 - COUNT_OVERLAP))
                            .width(REEL_PET)
                            .graphicsLayer { alpha = reelAmount.value },
                    )
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        .padding(bottom = pinnedRoom()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        stringResource(R.string.pick_every_reel_you_scroll_hits_it),
                        style = MaterialTheme.typography.headlineMedium,
                        color = c.textPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .padding(top = 16.dp, start = RcDimens.ScreenPadding, end = RcDimens.ScreenPadding),
                    )
                    Spacer(Modifier.height(12.dp))
                    // The stage stands here
                    Spacer(Modifier.height(stageHeight).onPlaced { slotTop = it.positionInParent().y })
                    Spacer(Modifier.height(14.dp))
                    Text(choice.label, style = MaterialTheme.typography.titleLarge, color = c.textPrimary, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(14.dp))
                    TileRow(choice, onPick)
                }
                // Pet | On a reel, at the top of the stage, over the pet and the reel
                slotTop?.let { top ->
                    PickSwitch(
                        reel,
                        onReel = {
                            auto = false
                            reel = it
                        },
                        Modifier.align(Alignment.TopCenter).offset(y = with(density) { top.toDp() } + 10.dp),
                    )
                }
            }
        }
        PinnedButton(stringResource(R.string.pick_next), onNext, Modifier.align(Alignment.BottomCenter))
    }
}

// The scene over the whole page: at amount 0 the big pet in its light, at 1 the pet's box at the overlay's real size
// with its middle on target
@Composable
private fun PetLayer(
    picked: SceneRef,
    prepare: suspend (Int) -> PreparedScene?,
    count: Int,
    limit: Int,
    light: Boolean,
    petY: Dp,
    petSize: Dp,
    target: Offset,
    amount: () -> Float,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val petYPx = with(density) { petY.toPx() }
    val shrunk = REEL_PET / petSize
    Box(
        modifier.graphicsLayer {
            val p = amount()
            val s = 1f - p * (1f - shrunk)
            scaleX = s
            scaleY = s
            transformOrigin = TransformOrigin(0.5f, if (size.height > 0f) petYPx / size.height else 0.5f)
            translationX = p * (target.x - size.width / 2f)
            translationY = p * (target.y - petYPx)
        },
    ) {
        // A new victim is a new stage, so its first hit lands afresh
        key(picked) {
            Stage(
                prepare = prepare,
                count = count,
                limit = limit,
                dead = false,
                // The name is read once, with the line under the stage; the tile reads it again as the chosen one
                description = "",
                petY = petY,
                petSize = petSize,
                modifier = Modifier.fillMaxSize(),
                light = light,
                everyRiseHits = true,
            )
        }
    }
}

// The count as the overlay draws it over reels (overlay/CountView): the number alone on a 60% black capsule, sized
// from the widget, rolling up and bumping (BUMP_PEAK) as each hit lands. The demo never reaches the limit, so it
// never turns red. The reel is a picture, so TalkBack skips it.
@Composable
private fun ReelCount(count: Int, animate: Boolean, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val textSize = REEL_PET * COUNT_TEXT
    val style = MaterialTheme.typography.labelMedium.copy(
        fontSize = with(density) { textSize.toSp() },
        lineHeight = with(density) { textSize.toSp() },
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum",
    )
    val bump = remember { Animatable(1f) }
    var seen by remember { mutableIntStateOf(count) }
    LaunchedEffect(count) {
        if (count > seen && animate) {
            bump.snapTo(1f)
            bump.animateTo(BUMP_PEAK, tween((ROLL_MS / 2).toInt()))
            bump.animateTo(1f, tween((ROLL_MS / 2).toInt()))
        }
        seen = count
    }
    Box(modifier.clearAndSetSemantics { }, contentAlignment = Alignment.TopCenter) {
        Box(
            Modifier
                .padding(top = textSize * COUNT_CAPSULE * (BUMP_PEAK - 1) / 2)
                .graphicsLayer {
                    scaleX = bump.value
                    scaleY = bump.value
                }
                .height(textSize * COUNT_CAPSULE)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.6f))
                .padding(horizontal = textSize * COUNT_SIDE_PAD),
            contentAlignment = Alignment.Center,
        ) {
            RollingNumber(count, style = style, color = Color.White)
        }
    }
}

// Pet | On a reel, on the stage
@Composable
private fun PickSwitch(reel: Boolean, onReel: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    Row(
        modifier
            .clip(RoundedCornerShape(13.dp))
            .background(c.card)
            .padding(3.dp)
            .selectableGroup(),
    ) {
        listOf(false to stringResource(R.string.pick_switch_pet), true to stringResource(R.string.pick_switch_on_a_reel)).forEach { (value, label) ->
            val on = reel == value
            Box(
                Modifier
                    .height(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (on) c.selected else Color.Transparent)
                    .selectable(selected = on, role = Role.Tab, onClick = { onReel(value) })
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (on) c.onSelected else c.textSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

// The pretend reel's pages: bright on purpose, like the reels people scroll, so they're the same in both themes
private val REEL_TINTS = listOf(
    Color(0xFF00C6FF) to Color(0xFF0050D0),
    Color(0xFFFF7A59) to Color(0xFF7B2FF7),
    Color(0xFF11998E) to Color(0xFF1E5C4A),
    Color(0xFFF7971E) to Color(0xFFC0392B),
    Color(0xFFFC466B) to Color(0xFF3F5EFB),
)

// The pretend reel: an endless run of pages that slides up one for each new page. Only the page in view and the one
// coming in are composed. Sample chrome only: none of it can be tapped or read out.
@Composable
private fun PickReel(page: Int, animate: Boolean, modifier: Modifier = Modifier) {
    val offset = animateFloatAsState(page.toFloat(), if (animate) tween(SLIDE_ANIM_MS, easing = ReelEasing) else snap(), label = "pickReelPage")
    // Changes only when a page has gone by, so the slide itself is drawing work, not composition
    val first by remember { derivedStateOf { floor(offset.value).toInt() } }
    val handles = stringArrayResource(R.array.pick_reel_handles)
    Box(modifier.clipToBounds().background(Color.Black).clearAndSetSemantics { }) {
        for (index in first..first + 1) {
            key(index) {
                ReelPage(
                    index = index,
                    handle = handles[index.mod(handles.size)],
                    modifier = Modifier.fillMaxSize().graphicsLayer { translationY = (index - offset.value) * size.height },
                )
            }
        }
        Column(
            Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            RailIcon { Icon(Icons.Outlined.FavoriteBorder, null, tint = Color.White, modifier = Modifier.size(26.dp)) }
            RailCount(stringResource(R.string.pick_reel_likes))
            RailIcon { Icon(Icons.AutoMirrored.Outlined.Chat, null, tint = Color.White, modifier = Modifier.size(24.dp)) }
            RailCount(stringResource(R.string.pick_reel_comments))
            RailIcon { Icon(Icons.AutoMirrored.Outlined.Send, null, tint = Color.White, modifier = Modifier.size(24.dp)) }
        }
    }
}

@Composable
private fun RailIcon(icon: @Composable () -> Unit) = Box(Modifier.padding(top = 10.dp)) { icon() }

@Composable
private fun RailCount(text: String) {
    Text(text, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 2.dp))
}

// One page: a gradient with soft light blobs, and a caption (avatar, handle, two grey lines)
@Composable
private fun ReelPage(index: Int, handle: String, modifier: Modifier = Modifier) {
    val (from, to) = REEL_TINTS[index.mod(REEL_TINTS.size)]
    Box(
        modifier.drawWithCache {
            val random = Random(index + 3)
            val backdrop = Brush.linearGradient(listOf(from, to), start = Offset.Zero, end = Offset(size.width * 0.35f, size.height))
            val blobs = List(3) { k ->
                val radius = size.width * (0.24f + random.nextFloat() * 0.18f)
                val centre = Offset(random.nextFloat() * size.width, size.height * (0.18f + random.nextFloat() * 0.5f))
                val tint = if (k % 2 == 1) Color.White.copy(alpha = 0.35f) else to.copy(alpha = 0.85f)
                Triple(Brush.radialGradient(listOf(tint, tint.copy(alpha = 0f)), center = centre, radius = radius), centre, radius)
            }
            onDrawBehind {
                drawRect(backdrop)
                blobs.forEach { (brush, centre, radius) -> drawCircle(brush, radius, centre) }
            }
        },
    ) {
        Column(
            Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = 22.dp).fillMaxWidth(0.72f),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(26.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.35f)))
                Spacer(Modifier.width(8.dp))
                Text(handle, color = Color.White, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), maxLines = 1)
            }
            Box(Modifier.fillMaxWidth(0.85f).height(7.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.55f)))
            Box(Modifier.fillMaxWidth(0.55f).height(7.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.55f)))
        }
    }
}

// Five tiles in a centred row; if the screen is too narrow for them the row scrolls
@Composable
private fun TileRow(selected: SceneChoice, onPick: (SceneRef) -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = TILE_EDGE),
            horizontalArrangement = Arrangement.spacedBy(TILE_GAP),
        ) {
            PICK_CHOICES.forEach { choice ->
                Tile(choice, selected = choice == selected, onClick = { onPick(choice.ref) })
            }
        }
    }
}

@Composable
private fun Tile(choice: SceneChoice, selected: Boolean, onClick: () -> Unit) {
    val c = RcTheme.colors
    val shape = RoundedCornerShape(16.dp)
    // The chosen tile scrolls into view if the row is cut off
    val inView = remember { BringIntoViewRequester() }
    LaunchedEffect(selected) { if (selected) inView.bringIntoView() }
    Box(
        Modifier
            .bringIntoViewRequester(inView)
            .size(TILE_SIZE)
            .clip(shape)
            .background(c.card)
            .then(if (selected) Modifier.border(2.dp, c.ring, shape) else Modifier)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = choice.label },
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(tileArt(choice)), contentDescription = null, modifier = Modifier.size(TILE_ART))
    }
}

@Composable
private fun PreviewPick(picked: SceneChoice, dark: Boolean) = DoomPetTheme(darkTheme = dark) {
    PickScreen(picked.ref, 30, prepare = { null }, onPick = {}, onNext = {})
}

@Preview(name = "Pick, light", widthDp = 390, heightDp = 844)
@Composable
private fun PickLight() = PreviewPick(SceneChoice.WET_CAT, dark = false)

@Preview(name = "Pick, dark, duckling", widthDp = 390, heightDp = 844)
@Composable
private fun PickDark() = PreviewPick(SceneChoice.DUCKLING, dark = true)

@Preview(name = "Pick, small, big font", widthDp = 360, heightDp = 640, fontScale = 1.3f)
@Composable
private fun PickSmall() = PreviewPick(SceneChoice.BRAIN, dark = false)
