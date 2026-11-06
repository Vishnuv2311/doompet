package dev.vishnuv.realitycheck.ui.builder

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.ui.theme.RcTheme

// Why the button under some words is off (wordsTooShort). Both builder tabs show it.
@Composable
internal fun MoreWordsLine(modifier: Modifier = Modifier) {
    Text(
        stringResource(R.string.scene_words_a_few_more),
        style = MaterialTheme.typography.bodySmall,
        color = RcTheme.colors.textSecondary,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}
