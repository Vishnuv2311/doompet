package dev.vishnuv.realitycheck.ui.onboarding

import dev.vishnuv.realitycheck.R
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
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.overlay.SceneChoice
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val PICK_PET_MAX = 220.dp
private const val PICK_PET_SHARE = 0.30f
private val TILE_SIZE = 50.dp
private val TILE_ART = 42.dp
// Six tiles and their gaps and margins come to 354 dp, so they fit a 360 dp screen
private val TILE_GAP = 6.dp
private val TILE_EDGE = 12.dp

// Second screen: Welcome's frame with a row of victims to choose from. Each newly picked victim takes one
// hit on its own, AUTO_THROW_MS after it appears; there's no throw pill here.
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
    // Each victim starts uncounted, so each one's first hit lands once it shows
    var throws by rememberSaveable(picked) { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    // Where the pet goes, from the stage slot's place once it is laid out
    var slotCentre by remember { mutableStateOf<Float?>(null) }
    BoxWithConstraints(modifier.fillMaxSize().background(c.stageEdge)) {
        val page = maxHeight
        val petSize = minOf(PICK_PET_MAX, page * PICK_PET_SHARE)
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().heightIn(min = page)) {
                slotCentre?.let { centre ->
                    // A new victim is a new stage, so its arrival (and its hit) happens afresh. Not
                    // gated on onReady's firing for anything but that one hit.
                    key(picked) {
                        DemoStage(
                            prepare = prepare,
                            limit = limit,
                            throws = throws,
                            petSize = petSize,
                            petY = with(density) { centre.toDp() },
                            // The name is read once, with the line under the pet; the tile reads it again as the chosen one
                            description = "",
                            modifier = Modifier.matchParentSize(),
                            onReady = {
                                if (throws == 0) {
                                    scope.launch {
                                        delay(AUTO_THROW_MS)
                                        if (throws == 0 && canThrow(0, limit)) throws = 1
                                    }
                                }
                            },
                        )
                    }
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        .padding(bottom = pinnedRoom()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        stringResource(R.string.pick_who_s_taking_the_hits),
                        style = MaterialTheme.typography.headlineMedium,
                        color = c.textPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .padding(top = 16.dp, start = RcDimens.ScreenPadding, end = RcDimens.ScreenPadding),
                    )
                    Spacer(Modifier.height(16.dp))
                    // The pet stands here
                    Spacer(
                        Modifier.height(petSize).onPlaced {
                            slotCentre = it.positionInParent().y + it.size.height / 2f
                        },
                    )
                    // Past the light's lower edge: grey text on the light's mid-tone pool fails 4.5:1 in the day theme
                    Spacer(Modifier.height(24.dp))
                    // One node for TalkBack: the name and its line
                    Column(
                        Modifier.semantics(mergeDescendants = true) {},
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(choice.label, style = MaterialTheme.typography.titleLarge, color = c.textPrimary, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            pickLine(limit, choice),
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.textSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = RcDimens.ScreenPadding),
                        )
                    }
                    Spacer(Modifier.height(24.dp))
                    TileRow(choice, onPick)
                }
            }
        }
        PinnedButton(stringResource(R.string.pick_next), onNext, Modifier.align(Alignment.BottomCenter))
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
            .then(if (selected) Modifier.border(2.dp, c.textPrimary, shape) else Modifier)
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
private fun PickLight() = PreviewPick(SceneChoice.CAT, dark = false)

@Preview(name = "Pick, dark, panda", widthDp = 390, heightDp = 844)
@Composable
private fun PickDark() = PreviewPick(SceneChoice.PANDA, dark = true)

@Preview(name = "Pick, small, big font", widthDp = 360, heightDp = 640, fontScale = 1.3f)
@Composable
private fun PickSmall() = PreviewPick(SceneChoice.CAR, dark = false)
