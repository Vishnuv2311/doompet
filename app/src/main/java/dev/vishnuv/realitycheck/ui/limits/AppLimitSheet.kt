package dev.vishnuv.realitycheck.ui.limits

import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vishnuv.realitycheck.blockscreen.Align
import dev.vishnuv.realitycheck.blockscreen.Background
import dev.vishnuv.realitycheck.blockscreen.BlockDesign
import dev.vishnuv.realitycheck.blockscreen.DesignFont
import dev.vishnuv.realitycheck.blockscreen.Pill
import dev.vishnuv.realitycheck.blockscreen.Shown
import dev.vishnuv.realitycheck.blockscreen.TextLayer
import dev.vishnuv.realitycheck.limits.DEFAULT_LIMIT_MIN
import dev.vishnuv.realitycheck.limits.LIMIT_PRESETS_MIN
import dev.vishnuv.realitycheck.limits.stepMinutes
import dev.vishnuv.realitycheck.ui.blockscreen.BlockPreviewPhone
import dev.vishnuv.realitycheck.ui.blockscreen.BlockPreviewScreen
import dev.vishnuv.realitycheck.ui.blockscreen.PREVIEW_H_DP
import dev.vishnuv.realitycheck.ui.components.RcAccentButton
import dev.vishnuv.realitycheck.ui.components.RcConfirmDialog
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcTextAction
import dev.vishnuv.realitycheck.ui.components.rcButton
import dev.vishnuv.realitycheck.ui.components.tileLine
import dev.vishnuv.realitycheck.ui.home.sheetWell
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlinx.coroutines.launch

// One app's daily limit: a stepper and four presets, laid out like the home's reel limit, then the app's block screen.
// Opened with no limit it starts at the default; with one, at the saved value. Save, Remove and the buttons that open
// the editor close the sheet first, then call back once, however fast the taps.
// [shown] is null while the block screen's design is being read. [sharedExists] says whether a shared design exists,
// [petName] names the pet in the copy, and [preview] draws the block screen at full size for the small phone.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppLimitSheet(
    app: String,
    icon: ImageBitmap?,
    current: Int?,
    usedMs: Long?,
    shown: Shown?,
    sharedExists: Boolean,
    petName: String,
    preview: @Composable (Modifier) -> Unit,
    onSave: (Int) -> Unit,
    onRemove: () -> Unit,
    onMake: (limitToSave: Int?) -> Unit,
    onEdit: (shared: Boolean, limitToSave: Int?) -> Unit,
    onUsePet: () -> Unit,
    onPreview: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = RcTheme.colors
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var value by rememberSaveable(app) { mutableIntStateOf(current ?: DEFAULT_LIMIT_MIN) }
    var finished by remember { mutableStateOf(false) }
    var asking by rememberSaveable(app) { mutableStateOf(false) }

    // Save, Remove and the editor share one guard, so the sheet answers once per opening
    fun finish(then: () -> Unit) {
        if (finished) return
        finished = true
        scope.launch { state.hide() }.invokeOnCompletion { then() }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = c.sheet) {
        AppLimitSheetBody(
            app = app,
            icon = icon,
            current = current,
            usedMs = usedMs,
            value = value,
            onValue = { value = it },
            shown = shown,
            sharedExists = sharedExists,
            petName = petName,
            preview = preview,
            onSave = { finish { onSave(value) } },
            onRemove = { finish(onRemove) },
            // One save in the editor covers a new or changed limit too
            onMake = { finish { onMake(limitToSave(current, value)) } },
            onEdit = { shared -> finish { onEdit(shared, limitToSave(current, value)) } },
            onUsePet = { asking = true },
            onPreview = onPreview,
        )
    }
    val ask = shown?.let { useThePetQuestion(it, sharedExists, app, petName) }
    if (asking && ask != null) {
        RcConfirmDialog(
            title = ask.title,
            text = ask.text,
            keepText = stringResource(R.string.app_limit_keep_design),
            goText = ask.go,
            onKeep = { asking = false },
            onGo = {
                asking = false
                onUsePet()
            },
        )
    }
}

// The sheet's content, stateless so the previews can draw it
@Composable
internal fun AppLimitSheetBody(
    app: String,
    icon: ImageBitmap?,
    current: Int?,
    usedMs: Long?,
    value: Int,
    onValue: (Int) -> Unit,
    shown: Shown?,
    sharedExists: Boolean,
    petName: String,
    preview: @Composable (Modifier) -> Unit,
    onSave: () -> Unit,
    onRemove: () -> Unit,
    onMake: () -> Unit,
    onEdit: (shared: Boolean) -> Unit,
    onUsePet: () -> Unit,
    onPreview: () -> Unit,
) {
    val c = RcTheme.colors
    val well = sheetWell(c)
    // Scrolls in landscape and at large fonts, so Save is always reachable
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = RcDimens.ScreenPadding)
            .padding(bottom = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(well), contentAlignment = Alignment.Center) {
                AppIconContent(icon, app, iconSize = 28.dp)
            }
            Spacer(Modifier.width(14.dp))
            Text(
                stringResource(R.string.app_limit_how_long_a_day_on, app),
                style = MaterialTheme.typography.headlineSmall,
                color = c.textPrimary,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(22.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            StepButton(Icons.Rounded.Remove, stringResource(R.string.app_limit_shorter), well) { onValue(stepMinutes(value, -1)) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                val text = formatMinutes(value)
                // Sized in dp, not sp: a big font setting would push "1h 15m" past the room between the
                // buttons and clip it. The longer the text, the smaller it is.
                val size = when {
                    text.length <= 4 -> 72.dp
                    text.length <= 6 -> 44.dp
                    else -> 38.dp
                }
                Box(Modifier.height(80.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text,
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = with(LocalDensity.current) { size.toSp() },
                            lineHeight = with(LocalDensity.current) { (size + 4.dp).toSp() },
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = c.textPrimary,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                Text(stringResource(R.string.app_limit_a_day), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            }
            StepButton(Icons.Rounded.Add, stringResource(R.string.app_limit_longer), well) { onValue(stepMinutes(value, +1)) }
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LIMIT_PRESETS_MIN.forEach { preset ->
                val on = preset == value
                Box(
                    Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (on) c.selected else well)
                        .selectable(selected = on, role = Role.RadioButton) { onValue(preset) },
                    contentAlignment = Alignment.Center,
                ) {
                    // Grey on the dark well is under 4.5:1, so the unchosen presets are full-strength text
                    Text(
                        formatMinutes(preset),
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        color = if (on) c.onSelected else c.textPrimary,
                        maxLines = 1,
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            limitHelper(app, value, usedMs),
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = c.textSecondary,
        )
        Spacer(Modifier.height(22.dp))
        Text(
            stringResource(R.string.app_limit_block_screen),
            style = MaterialTheme.typography.bodyMedium,
            color = c.textSecondary,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(10.dp))
        BlockSection(app, shown, sharedExists, petName, well, preview, onMake, onEdit, onUsePet, onPreview)
        Spacer(Modifier.height(20.dp))
        RcAccentButton(stringResource(R.string.block_editor_save), onClick = onSave, modifier = Modifier.fillMaxWidth())
        if (current != null) {
            Spacer(Modifier.height(4.dp))
            RcTextAction(stringResource(R.string.app_limit_remove_limit), onClick = onRemove, modifier = Modifier.fillMaxWidth(), color = c.danger)
        }
    }
}

// The block screen's card: the small phone, then what it is and what can be done with it. At large fonts the words
// and buttons go under the phone, where they have the card's whole width.
@Composable
private fun BlockSection(
    app: String,
    shown: Shown?,
    sharedExists: Boolean,
    petName: String,
    fill: Color,
    preview: @Composable (Modifier) -> Unit,
    onMake: () -> Unit,
    onEdit: (shared: Boolean) -> Unit,
    onUsePet: () -> Unit,
    onPreview: () -> Unit,
) {
    val stacked = LocalDensity.current.fontScale >= STACK_FONT_SCALE
    val card = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(fill).padding(12.dp)
    val phone = @Composable { BlockPreviewPhone(onClick = onPreview, screen = preview) }
    if (stacked) {
        Column(card) {
            phone()
            Spacer(Modifier.height(14.dp))
            BlockMeta(app, shown, sharedExists, petName, onMake, onEdit, onUsePet, Modifier.fillMaxWidth())
        }
    } else {
        Row(card) {
            phone()
            Spacer(Modifier.width(14.dp))
            // As tall as the phone at least, with the buttons at its foot
            BlockMeta(
                app, shown, sharedExists, petName, onMake, onEdit, onUsePet,
                Modifier.weight(1f).heightIn(min = PREVIEW_H_DP.dp).padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun BlockMeta(
    app: String,
    shown: Shown?,
    sharedExists: Boolean,
    petName: String,
    onMake: () -> Unit,
    onEdit: (shared: Boolean) -> Unit,
    onUsePet: () -> Unit,
    modifier: Modifier,
) {
    val c = RcTheme.colors
    // Nothing until the design is read, so a button never changes under a finger
    if (shown == null) {
        Box(modifier)
        return
    }
    Column(modifier, verticalArrangement = Arrangement.SpaceBetween) {
        Column {
            if (shown == Shown.PET) {
                DefaultTag()
                Spacer(Modifier.height(10.dp))
            }
            Text(
                when (shown) {
                    Shown.PET -> stringResource(R.string.app_limit_the_pet)
                    Shown.OWN -> stringResource(R.string.app_limit_your_design)
                    Shown.SHARED -> stringResource(R.string.app_limit_shared_by_all_limited_apps)
                },
                style = MaterialTheme.typography.titleMedium,
                color = c.textPrimary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                when (shown) {
                    Shown.PET -> stringResource(R.string.app_limit_at_today_s_stage_with, petName, app)
                    Shown.OWN -> stringResource(R.string.app_limit_only_shows_it_tap_it, app)
                    Shown.SHARED -> stringResource(R.string.app_limit_every_limited_app_without_its)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = c.textSecondary,
            )
        }
        Column(Modifier.padding(top = 16.dp)) {
            when (shown) {
                Shown.PET -> SmallButton(Icons.Rounded.Add, stringResource(R.string.app_limit_make_your_own), onMake)
                Shown.OWN -> {
                    SmallButton(Icons.Rounded.Edit, stringResource(R.string.app_limit_edit)) { onEdit(false) }
                    DimAction(if (sharedExists) stringResource(R.string.app_limit_use_the_shared_design) else stringResource(R.string.app_limit_use_the_pet), onUsePet)
                }
                Shown.SHARED -> {
                    SmallButton(Icons.Rounded.Edit, stringResource(R.string.app_limit_edit)) { onEdit(true) }
                    Spacer(Modifier.height(8.dp))
                    SmallButton(Icons.Rounded.Add, stringResource(R.string.app_limit_make_one_for, app), onMake)
                    DimAction(stringResource(R.string.app_limit_use_the_pet), onUsePet)
                }
            }
        }
    }
}

// "Default", outlined, over the pet's title
@Composable
private fun DefaultTag() {
    val c = RcTheme.colors
    Box(
        Modifier
            .heightIn(min = 24.dp)
            .border(1.dp, c.textTertiary, CircleShape)
            .padding(horizontal = 10.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(stringResource(R.string.app_limit_default), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = c.textSecondary)
    }
}

// The card's buttons: a raised fill on the card, white in light, with the label wrapping at large fonts
@Composable
private fun SmallButton(icon: ImageVector, text: String, onClick: () -> Unit) {
    val c = RcTheme.colors
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (c.isDark) RaisedDark else Color.White)
            .then(if (c.isDark) Modifier else Modifier.border(1.dp, c.tileLine, shape))
            .rcButton(text, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = c.textPrimary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = c.textPrimary, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DimAction(text: String, onClick: () -> Unit) {
    Spacer(Modifier.height(4.dp))
    RcTextAction(text, onClick, Modifier.fillMaxWidth(), color = RcTheme.colors.textSecondary)
}

// The limit the editor saves with the design: the stepper's value when it is new or changed, else null
internal fun limitToSave(current: Int?, value: Int): Int? = if (current == null || value != current) value else null

// What "Use the pet" (or "Use the shared design") asks, from the mockup: what is deleted, and what shows instead
internal data class UsePetQuestion(val title: String, val text: String, val go: String)

internal fun useThePetQuestion(shown: Shown, sharedExists: Boolean, app: String, pet: String): UsePetQuestion? = when {
    shown == Shown.OWN && sharedExists -> UsePetQuestion(
        str(R.string.app_limit_use_the_shared_design_2),
        str(R.string.app_limit_s_own_design_is_deleted, app),
        str(R.string.app_limit_use_shared),
    )
    shown == Shown.OWN -> UsePetQuestion(
        str(R.string.app_limit_use_the_pet_again),
        str(R.string.app_limit_your_design_is_deleted_the, app, pet),
        str(R.string.app_limit_use_the_pet),
    )
    shown == Shown.SHARED -> UsePetQuestion(
        str(R.string.app_limit_use_the_pet_on_every),
        str(R.string.app_limit_the_shared_design_is_deleted, pet),
        str(R.string.app_limit_use_the_pet),
    )
    else -> null
}

// From here up the card's words go under the phone
private const val STACK_FONT_SCALE = 1.5f
// A step above the dark card (sheetWell, 0xFF3A3A3D), as the mockup's buttons are a step above its card;
// at the card's own colour the buttons vanished into it
private val RaisedDark = Color(0xFF4A423C)

@Composable
private fun StepButton(icon: ImageVector, description: String, fill: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(fill)
            .rcButton(description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = RcTheme.colors.textPrimary, modifier = Modifier.size(28.dp))
    }
}

// ---- Previews: the sheet in each block screen state, light and dark, and at a large font ----

private val PreviewDesign = BlockDesign(
    aspect = 390f / 844f,
    background = Background.Colour(0xFFE8685A.toInt()),
    layers = listOf(
        TextLayer("a", "Not today.", 0xFFFFFFFF.toInt(), DesignFont.SERIF_BOLD, Pill.NONE, Align.CENTER, 0.5f, 0.3f, 1.8f, 0f),
        TextLayer("b", "Every app gets the same answer.", 0xFFFFFFFF.toInt(), DesignFont.TYPEWRITER, Pill.SOLID, Align.CENTER, 0.5f, 0.43f, 0.72f, 0f),
    ),
)

@Composable
private fun PreviewSheet(dark: Boolean, shown: Shown, sharedExists: Boolean = false) = DoomPetTheme(darkTheme = dark) {
    Box(Modifier.background(RcTheme.colors.sheet).padding(top = 24.dp)) {
        AppLimitSheetBody(
            app = "Instagram",
            icon = null,
            current = 45,
            usedMs = 27 * 60_000L,
            value = 45,
            onValue = {},
            shown = shown,
            sharedExists = sharedExists,
            petName = "Cat",
            preview = { m ->
                BlockPreviewScreen("Instagram", 45, PreviewDesign.takeIf { shown != Shown.PET }, null, null, dead = false, modifier = m)
            },
            onSave = {},
            onRemove = {},
            onMake = {},
            onEdit = {},
            onUsePet = {},
            onPreview = {},
        )
    }
}

@Preview(name = "Sheet, pet, light", widthDp = 390, heightDp = 900)
@Composable
private fun SheetPetLight() = PreviewSheet(dark = false, shown = Shown.PET)

@Preview(name = "Sheet, pet, dark", widthDp = 390, heightDp = 900)
@Composable
private fun SheetPetDark() = PreviewSheet(dark = true, shown = Shown.PET)

@Preview(name = "Sheet, own, light", widthDp = 390, heightDp = 900)
@Composable
private fun SheetOwnLight() = PreviewSheet(dark = false, shown = Shown.OWN)

@Preview(name = "Sheet, own, dark", widthDp = 390, heightDp = 900)
@Composable
private fun SheetOwnDark() = PreviewSheet(dark = true, shown = Shown.OWN)

@Preview(name = "Sheet, own over shared, light", widthDp = 390, heightDp = 900)
@Composable
private fun SheetOwnOverSharedLight() = PreviewSheet(dark = false, shown = Shown.OWN, sharedExists = true)

@Preview(name = "Sheet, shared, light", widthDp = 390, heightDp = 900)
@Composable
private fun SheetSharedLight() = PreviewSheet(dark = false, shown = Shown.SHARED, sharedExists = true)

@Preview(name = "Sheet, shared, dark", widthDp = 390, heightDp = 900)
@Composable
private fun SheetSharedDark() = PreviewSheet(dark = true, shown = Shown.SHARED, sharedExists = true)

@Preview(name = "Sheet, shared, big font", widthDp = 360, heightDp = 1400, fontScale = 2f)
@Composable
private fun SheetSharedBigFont() = PreviewSheet(dark = false, shown = Shown.SHARED, sharedExists = true)

@Preview(name = "Sheet, pet, big font", widthDp = 360, heightDp = 1400, fontScale = 2f)
@Composable
private fun SheetPetBigFont() = PreviewSheet(dark = true, shown = Shown.PET)
