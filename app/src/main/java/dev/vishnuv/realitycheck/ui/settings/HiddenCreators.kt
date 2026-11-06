package dev.vishnuv.realitycheck.ui.settings

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vishnuv.realitycheck.data.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// Settings' "Hidden creators" row: how many creators this phone keeps out of the market, and Clear. The row is
// only there while there is something to clear.

fun hiddenSummary(count: Int): String = if (count == 1) "1 creator hidden" else str(R.string.hidden_creators_creators_hidden, count)

@HiltViewModel
class HiddenCreatorsViewModel @Inject constructor(
    private val settings: SettingsRepository,
) : ViewModel() {
    val count: StateFlow<Int> = settings.hiddenCreators.map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun clear() {
        viewModelScope.launch { settings.clearHiddenCreators() }
    }
}

// The count and Clear, from the model: what SettingsScreen hands to SettingsContent
@Composable
internal fun hiddenCreatorsState(model: HiddenCreatorsViewModel = hiltViewModel()): Pair<Int, () -> Unit> {
    val count by model.count.collectAsStateWithLifecycle()
    return count to model::clear
}
