package dev.vishnuv.realitycheck.ui.market

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.market.MarketSort
import dev.vishnuv.realitycheck.ui.components.RcCheckBadge
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcMotion
import dev.vishnuv.realitycheck.ui.components.rcPressScale
import dev.vishnuv.realitycheck.ui.components.rememberMotionOn
import dev.vishnuv.realitycheck.ui.components.rememberRcPress
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlinx.coroutines.launch

// The sort chip's sheet (the owner's option A): "Sort scenes", then the four sorts, each with its icon, its name, a
// line saying what it means, and the check on the one in use. A tap picks that sort and closes the sheet.

// Each sort's mark, in the sheet and nowhere else
private val MarketSort.icon: ImageVector
    get() = when (this) {
        MarketSort.HOT -> Icons.Rounded.LocalFireDepartment
        MarketSort.TRENDING -> Icons.AutoMirrored.Rounded.TrendingUp
        MarketSort.POPULAR -> Icons.Rounded.EmojiEvents
        MarketSort.NAME -> Icons.Rounded.SortByAlpha
    }

// The sheet around the rows. The caller owns whether it is open (onDismiss closes it).
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MarketSortSheet(current: MarketSort, onPick: (MarketSort) -> Unit, onDismiss: () -> Unit) {
    val c = RcTheme.colors
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = c.sheet,
        dragHandle = { BottomSheetDefaults.DragHandle(color = c.textTertiary) },
    ) {
        MarketSortContent(current, onPick = { sort ->
            // The tray reorders behind the sheet as it slides away, and the check moves to the new row on its way
            onPick(sort)
            scope.launch { sheet.hide() }.invokeOnCompletion { if (!sheet.isVisible) onDismiss() }
        })
    }
}

@Composable
internal fun MarketSortContent(current: MarketSort, onPick: (MarketSort) -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    // The rows' own 8 dp inset lines their icons up with the title at the screen's edge
    Column(
        modifier
            .navigationBarsPadding()
            .padding(horizontal = RcDimens.ScreenPadding - ROW_INSET)
            .padding(bottom = 16.dp),
    ) {
        Text(
            stringResource(R.string.market_sort_title),
            style = MaterialTheme.typography.headlineSmall,
            color = c.textPrimary,
            modifier = Modifier.padding(start = ROW_INSET, end = ROW_INSET, bottom = 8.dp).semantics { heading() },
        )
        val haptics = LocalHapticFeedback.current
        Column(Modifier.selectableGroup()) {
            MarketSort.entries.forEach { sort ->
                SortRow(sort, on = sort == current) {
                    // A new sort is a step; picking the one in use only closes the sheet
                    if (sort != current) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onPick(sort)
                }
            }
        }
    }
}

private val ROW_INSET = 8.dp

// One sort: its icon on a small tile, its name over its line, and the check when it is the one in use. TalkBack
// hears one choice in a group ("Hot, Used most in the last few days, selected").
@Composable
private fun SortRow(sort: MarketSort, on: Boolean, onClick: () -> Unit) {
    val c = RcTheme.colors
    val motion = rememberMotionOn()
    val press = rememberRcPress()
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .rcPressScale(press)
            .fillMaxWidth()
            .clip(shape)
            .selectable(selected = on, interactionSource = press.source, indication = ripple(), role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = ROW_INSET, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(c.card),
            contentAlignment = Alignment.Center,
        ) {
            Icon(sort.icon, contentDescription = null, tint = c.accent, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(sort.label),
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                color = c.textPrimary,
            )
            Text(
                stringResource(sort.line),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                color = c.textSecondary,
            )
        }
        // The check pops onto the picked row (it is still there for the sheet's way out); with animations off it
        // just moves
        Box(Modifier.size(24.dp)) {
            // Named in full: inside the Row the short name means the Row's version, which this Box can't call
            androidx.compose.animation.AnimatedVisibility(
                visible = on,
                enter = if (motion) scaleIn(RcMotion.bouncy()) else EnterTransition.None,
                exit = if (motion) scaleOut(tween(120)) else ExitTransition.None,
            ) { RcCheckBadge() }
        }
    }
}

// ---- Previews ----

@Composable
private fun PreviewSort(dark: Boolean, current: MarketSort) {
    DoomPetTheme(darkTheme = dark) {
        Box(Modifier.background(RcTheme.colors.sheet)) {
            MarketSortContent(current, onPick = {})
        }
    }
}

@Preview(name = "Sort sheet, light", widthDp = 411)
@Composable
private fun SortLightPreview() = PreviewSort(false, MarketSort.HOT)

@Preview(name = "Sort sheet, dark", widthDp = 411)
@Composable
private fun SortDarkPreview() = PreviewSort(true, MarketSort.TRENDING)
