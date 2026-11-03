package dev.vishnuv.realitycheck.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcSecondaryButton
import dev.vishnuv.realitycheck.ui.onboarding.READS
import dev.vishnuv.realitycheck.ui.onboarding.ReadRow
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import kotlinx.coroutines.launch

/**
 * "What DoomPet reads": the Accessibility screen's own list ([READS], so the two never drift), then what
 * Our AI sends away. The caller owns whether it is open ([onDismiss] closes it).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadsSheet(onDismiss: () -> Unit) {
    val c = RcTheme.colors
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = c.sheet,
        dragHandle = { BottomSheetDefaults.DragHandle(color = c.textTertiary) },
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = RcDimens.ScreenPadding)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("What DoomPet reads", style = MaterialTheme.typography.headlineSmall, color = c.textPrimary)
            READS.forEach { ReadLine(it) }
            Text(
                "Only if you use Our AI",
                style = MaterialTheme.typography.labelMedium,
                color = c.textSecondary,
                modifier = Modifier.padding(top = 6.dp),
            )
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = c.textPrimary, fontWeight = FontWeight.SemiBold)) {
                        append("Your words and photo go to DoomPet's server and OpenAI")
                    }
                    withStyle(SpanStyle(color = c.textSecondary)) {
                        append(" to draw the scene. The server deletes the photo after 7 days.")
                    }
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            RcSecondaryButton(
                "Done",
                onClick = { scope.launch { state.hide() }.invokeOnCompletion { onDismiss() } },
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun ReadLine(row: ReadRow) {
    val c = RcTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        Icon(row.icon, contentDescription = null, tint = c.textPrimary, modifier = Modifier.padding(top = 1.dp).size(18.dp))
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = c.textPrimary, fontWeight = FontWeight.SemiBold)) { append(row.bold) }
                withStyle(SpanStyle(color = c.textSecondary)) { append(row.rest) }
            },
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
    }
}
