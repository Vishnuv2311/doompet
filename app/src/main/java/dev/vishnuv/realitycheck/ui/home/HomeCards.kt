package dev.vishnuv.realitycheck.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcPrimaryButton
import dev.vishnuv.realitycheck.ui.components.RcSecondaryButton
import dev.vishnuv.realitycheck.ui.theme.RcTheme

/**
 * The one card Home may show under the count, in the pet's voice, each asked once ever:
 * - NOTES: notifications, once the pet has been hit (it means something by then). Android 13+ only, where the
 *   app has to ask; never while notifications are already allowed.
 * - WIDGET: the home screen widget, the first visit after a day the pet survived (the same moment as the review
 *   ask). Only where the launcher can place it, and never with one already there.
 * - KEEP: on phones whose maker stops apps to save battery (KeepRunning), the steps that keep DoomPet on, as soon
 *   as tracking is on: without them it can go blind on the first night.
 * KEEP goes first, then NOTES: the earlier moments. None shows on a dead day or during setup.
 */
enum class HomeCard(val stat: String) { KEEP("keep_running"), NOTES("notes"), WIDGET("widget") }

data class CardFacts(
    val onboarded: Boolean,
    val deadNow: Boolean,
    val hitToday: Boolean,
    val notesNeedAsking: Boolean,
    val notesAsked: Boolean,
    val canPinWidget: Boolean,
    val hasWidget: Boolean,
    val widgetOffered: Boolean,
    val yesterdayCount: Int,
    val yesterdayLimit: Int,
    val watching: Boolean,
    val keepNeeded: Boolean = false,
    val keepAsked: Boolean = false,
)

fun homeCard(f: CardFacts): HomeCard? {
    if (!f.onboarded || f.deadNow) return null
    if (f.keepNeeded && !f.keepAsked && f.watching) return HomeCard.KEEP
    if (f.notesNeedAsking && !f.notesAsked && f.hitToday) return HomeCard.NOTES
    val survivedYesterday = f.yesterdayCount in 1 until f.yesterdayLimit
    if (f.canPinWidget && !f.hasWidget && !f.widgetOffered && survivedYesterday && f.watching) return HomeCard.WIDGET
    return null
}

@Composable
fun HomeCardView(card: HomeCard, onYes: () -> Unit, onNo: () -> Unit, modifier: Modifier = Modifier) {
    val c = RcTheme.colors
    val (line, no, yes) = when (card) {
        HomeCard.NOTES -> Triple(stringResource(R.string.home_cards_want_a_note_when_you), stringResource(R.string.home_cards_no_thanks), stringResource(R.string.home_cards_yes_tell_me))
        HomeCard.WIDGET -> Triple(stringResource(R.string.home_cards_yesterday_went_well_i_can), stringResource(R.string.keep_card_no), stringResource(R.string.home_cards_add_widget))
        HomeCard.KEEP -> Triple(stringResource(R.string.keep_card_line), stringResource(R.string.keep_card_no), stringResource(R.string.keep_card_yes))
    }
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = RcDimens.ScreenPadding)
            .clip(RoundedCornerShape(RcDimens.CardRadius))
            .background(c.card)
            .padding(18.dp),
    ) {
        Text(line, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RcSecondaryButton(
                no,
                onNo,
                Modifier.weight(1f).border(1.dp, c.border, RoundedCornerShape(RcDimens.ButtonRadius)),
            )
            RcPrimaryButton(yes, onYes, Modifier.weight(1f))
        }
    }
}
