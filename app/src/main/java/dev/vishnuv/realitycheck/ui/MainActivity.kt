package dev.vishnuv.realitycheck.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vishnuv.realitycheck.data.ReelDayDao
import dev.vishnuv.realitycheck.data.SettingsRepository
import dev.vishnuv.realitycheck.overlay.SceneChoice
import dev.vishnuv.realitycheck.service.ReelService
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class MainViewModel @Inject constructor(
    reelDays: ReelDayDao,
    private val settings: SettingsRepository,
) : ViewModel() {
    val today = reelDays.total(LocalDate.now().toString()).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val limit = settings.dailyLimit.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsRepository.DEFAULT_LIMIT)

    val scene = settings.scene.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SceneChoice.DEFAULT)

    fun pickScene(choice: SceneChoice) {
        viewModelScope.launch { settings.setScene(choice) }
    }

    fun changeLimit(by: Int) {
        viewModelScope.launch { settings.setDailyLimit(settings.dailyLimit.first() + by) }
    }
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels()
    private val trackingOn = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    val today by model.today.collectAsState()
                    val limit by model.limit.collectAsState()
                    val scene by model.scene.collectAsState()
                    Home(
                        trackingOn = trackingOn.value,
                        today = today,
                        limit = limit,
                        scene = scene,
                        onPickScene = model::pickScene,
                        onTurnOn = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                        onChangeLimit = model::changeLimit,
                    )
                }
            }
        }
    }

    // Android can turn the service off (updates, force stops), so this is checked on every return
    override fun onResume() {
        super.onResume()
        trackingOn.value = isServiceOn(this)
    }
}

private fun isServiceOn(context: Context): Boolean {
    val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
    val ours = ComponentName(context, ReelService::class.java).flattenToString()
    return enabled.split(':').any { it.equals(ours, ignoreCase = true) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Home(
    trackingOn: Boolean,
    today: Int,
    limit: Int,
    scene: SceneChoice,
    onPickScene: (SceneChoice) -> Unit,
    onTurnOn: () -> Unit,
    onChangeLimit: (Int) -> Unit,
) {
    Column(
        Modifier.safeDrawingPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("DoomPet", style = MaterialTheme.typography.headlineMedium)
        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (trackingOn) "Reel tracking is on" else "Reel tracking is off", style = MaterialTheme.typography.titleMedium)
                if (!trackingOn) {
                    Text("Turn on DoomPet in Accessibility settings so it can count reels in Instagram and YouTube.")
                    Button(onClick = onTurnOn) { Text("Open Accessibility settings") }
                }
            }
        }
        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Today: $today of $limit reels", style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Daily limit")
                    OutlinedButton(onClick = { onChangeLimit(-5) }) { Text("−5") }
                    Text("$limit")
                    OutlinedButton(onClick = { onChangeLimit(5) }) { Text("+5") }
                }
            }
        }
        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Scene", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SceneChoice.entries.forEach { choice ->
                        FilterChip(selected = choice == scene, onClick = { onPickScene(choice) }, label = { Text(choice.label) })
                    }
                }
            }
        }
    }
}
