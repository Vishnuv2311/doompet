package dev.vishnuv.realitycheck.doomscroll.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.doomscroll.Animal
import dev.vishnuv.realitycheck.ui.components.RcCheckBadge
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcSectionLabel
import dev.vishnuv.realitycheck.ui.theme.RcTheme

// Shared by the Doom Scroll tab and onboarding
internal val APP_NAMES = mapOf(
    "com.google.android.youtube" to "YouTube Shorts",
    "com.instagram.android" to "Instagram Reels",
    "com.zhiliaoapp.musically" to "TikTok",
    "com.ss.android.ugc.trill" to "TikTok (Asia)",
    "com.snapchat.android" to "Snapchat Spotlight",
    "com.twitter.android" to "X videos",
)

/** Avatar-style grid from the reference's "Change photo": gray tiles, check badge on the chosen one. */
@Composable
internal fun AnimalPicker(selected: Animal, onPick: (Animal) -> Unit) {
    val c = RcTheme.colors
    Column {
        RcSectionLabel(stringResource(R.string.doom_scroll_pick_animal))
        Spacer(Modifier.height(RcDimens.ItemGap))
        Row(
            modifier = Modifier.padding(horizontal = RcDimens.ScreenPadding),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Animal.entries.forEach { animal ->
                val isSelected = animal == selected
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(20.dp))
                            .background(c.card)
                            .then(if (isSelected) Modifier.border(1.5.dp, c.ink, RoundedCornerShape(20.dp)) else Modifier)
                            .selectable(selected = isSelected, role = Role.RadioButton) { onPick(animal) }
                            // One node per tile: the animated art (and the cat's z's) must not split or add to it
                            .clearAndSetSemantics {
                                contentDescription = animal.displayName
                                role = Role.RadioButton
                                this.selected = isSelected
                                onClick { onPick(animal); true }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        // Each pet doing its own thing: cat asleep, panda eating, dog wagging, bunny nibbling
                        AnimalBehaviour(animal = animal, modifier = Modifier.fillMaxSize(0.85f))
                        if (isSelected) {
                            RcCheckBadge(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp),
                                size = 20.dp,
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    // The tile already announces the name
                    Text(
                        animal.displayName,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelected) c.textPrimary else c.textSecondary,
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                }
            }
        }
    }
}
