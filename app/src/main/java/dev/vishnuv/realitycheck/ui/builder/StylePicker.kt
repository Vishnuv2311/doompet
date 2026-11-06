package dev.vishnuv.realitycheck.ui.builder

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcTextAction
import dev.vishnuv.realitycheck.ui.components.tile
import dev.vishnuv.realitycheck.ui.components.tileLine
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme

/** The picture that shows what a style looks like. */
@DrawableRes
fun KitStyle.sample(): Int = sample

/**
 * The style picker every tab shares: a heading with See all, a row of the first looks (the chosen one brought in), and
 * a sheet of them all by group. Your AI passes withNone = true; Our AI and the market have no None.
 */
@Composable
fun StylePicker(
    chosen: YourAiLook,
    onPick: (YourAiLook) -> Unit,
    withNone: Boolean,
    heading: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    edge: PaddingValues = PaddingValues(),
) {
    var all by rememberSaveable { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().padding(edge), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { heading() }
            RcTextAction(stringResource(R.string.your_ai_see_all, looks(withNone).size), { all = true })
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).selectableGroup().padding(edge),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            lookRow(chosen, withNone).forEach { look -> LookTile(look, look == chosen, { onPick(look) }, Modifier.width(76.dp)) }
        }
    }
    if (all) AllLooksSheet(chosen, withNone, onPick = { onPick(it); all = false }, onDismiss = { all = false })
}

// A look's sample in a square with its name under it; None shows a crossed circle
@Composable
private fun LookTile(look: YourAiLook, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier.clip(shape).selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(shape)
                .background(c.tile)
                .border(BorderStroke(if (selected) 2.5.dp else 1.dp, if (selected) c.textPrimary else c.tileLine), shape),
            contentAlignment = Alignment.Center,
        ) {
            val sample = look.sample
            if (sample == null) Icon(Icons.Rounded.Block, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(28.dp))
            else Image(painterResource(sample), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Text(
            if (look == YourAiLook.NONE) stringResource(R.string.your_ai_style_none_hint) else look.label,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 14.sp),
            color = if (selected) c.textPrimary else c.textSecondary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AllLooksSheet(chosen: YourAiLook, withNone: Boolean, onPick: (YourAiLook) -> Unit, onDismiss: () -> Unit) {
    val c = RcTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.sheet,
        dragHandle = { BottomSheetDefaults.DragHandle(color = c.textTertiary) },
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = RcDimens.ScreenPadding).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.your_ai_style), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
            LookGroup.entries.forEach { group ->
                FieldLabel(stringResource(groupName(group)))
                looks(withNone).filter { it.group == group }.chunked(SHEET_COLUMNS).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { look -> LookTile(look, look == chosen, { onPick(look) }, Modifier.weight(1f)) }
                        repeat(SHEET_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

private fun groupName(group: LookGroup) = when (group) {
    LookGroup.MOST -> R.string.your_ai_style_group_most
    LookGroup.DRAWN -> R.string.your_ai_style_group_drawn
    LookGroup.PAINTED -> R.string.your_ai_style_group_painted
    LookGroup.CRAFT -> R.string.your_ai_style_group_craft
    LookGroup.MOOD -> R.string.your_ai_style_group_mood
}

private const val SHEET_COLUMNS = 4

@Preview(name = "Style picker", widthDp = 360)
@Composable
private fun StylePickerPreview() = Column {
    listOf(false, true).forEach { dark ->
        DoomPetTheme(darkTheme = dark) {
            Box(Modifier.background(RcTheme.colors.background).padding(vertical = 16.dp)) {
                StylePicker(
                    chosen = KitStyle.ORIGAMI.look(),
                    onPick = {},
                    withNone = false,
                    heading = { FieldLabel("Style") },
                    edge = PaddingValues(horizontal = 16.dp),
                )
            }
        }
    }
}
