package dev.vishnuv.realitycheck.ui.settings

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.ui.components.rcPressScale
import dev.vishnuv.realitycheck.ui.components.rememberRcPress
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcIconCircle
import dev.vishnuv.realitycheck.ui.components.rcButton
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import dev.vishnuv.realitycheck.ui.components.rcEdge

// The pieces Settings' groups are built from. Values follow the mockup's c.css (.c-group, .gr, .c-state,
// .c-pillbtn).

private val GroupPad = 4.dp

/** A card with a 24 dp radius whose rows are told apart by a 1 dp line. */
@Composable
fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    val c = RcTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(RcDimens.CardRadius))
            .background(c.card)
            .rcEdge(c, RoundedCornerShape(RcDimens.CardRadius))
            .padding(vertical = GroupPad),
        content = content,
    )
}

/**
 * One row of a [SettingsGroup]: at least 64 dp tall, title over an optional grey line, [leading] and
 * [trailing] slots. With [onClick] the whole row is one button that says [label].
 */
@Composable
fun GroupRow(
    title: String,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    label: String = title,
    subtitleLines: Int = 2,
    tabularTitle: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val c = RcTheme.colors
    val line = c.border
    val pad = with(LocalDensity.current) { GroupPad.toPx() }
    // The row draws the line above itself unless it is the group's first, which sits at the group's padding
    var first by remember { mutableStateOf(true) }
    val press = rememberRcPress()
    Row(
        Modifier
            .fillMaxWidth()
            .onPlaced { first = it.positionInParent().y <= pad + 0.5f }
            .drawBehind { if (!first) drawRect(line, size = Size(size.width, 1.dp.toPx())) }
            // After the line, so only the row's content shrinks
            .rcPressScale(press)
            .then(if (onClick != null) Modifier.rcButton(label, press = press, onClick = onClick) else Modifier.semantics(mergeDescendants = true) {})
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium.let { if (tabularTitle) it.copy(fontFeatureSettings = "tnum") else it },
                color = c.textPrimary,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = c.textSecondary,
                    maxLines = subtitleLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing?.invoke()
    }
}

/** The 36 dp circle that holds a group row's icon. */
@Composable
fun RowCircle(content: @Composable () -> Unit) = RcIconCircle(size = 36.dp, content = content)

/** The state of a permission that is on: a dot and "On". */
@Composable
fun OnState() {
    val c = RcTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(c.textPrimary))
        Spacer(Modifier.width(6.dp))
        Text(
            stringResource(R.string.settings_on),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = c.textPrimary,
            maxLines = 1,
        )
    }
}

/**
 * A small 36 dp action inside a row. [ink] makes it the dark one; otherwise it is light (a bordered white in
 * light theme, a raised card in dark). It sits in a 48 dp box so it can be hit.
 */
@Composable
fun PillButton(text: String, ink: Boolean, onClick: () -> Unit) {
    val c = RcTheme.colors
    val shape = RoundedCornerShape(12.dp)
    val press = rememberRcPress()
    Box(Modifier.rcPressScale(press).sizeIn(minHeight = 48.dp).rcButton(text, press = press, onClick = onClick), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .height(36.dp)
                .clip(shape)
                .background(if (ink) c.ink else if (c.isDark) c.cardRaised else c.background)
                .then(if (!ink && !c.isDark) Modifier.border(1.dp, c.border, shape) else Modifier)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, lineHeight = 18.sp),
                color = if (ink) c.onInk else c.textPrimary,
                maxLines = 1,
            )
        }
    }
}
