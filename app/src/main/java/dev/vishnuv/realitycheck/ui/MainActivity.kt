package dev.vishnuv.realitycheck.ui

import android.content.ComponentName
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.data.ReelDayDao
import dev.vishnuv.realitycheck.data.SettingsRepository
import dev.vishnuv.realitycheck.overlay.FrameRange
import dev.vishnuv.realitycheck.overlay.LabScene
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.overlay.Scenes
import dev.vishnuv.realitycheck.overlay.frameRange
import dev.vishnuv.realitycheck.pack.InstalledPack
import dev.vishnuv.realitycheck.pack.PackRead
import dev.vishnuv.realitycheck.pack.PackReader
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.ui.builder.BuilderScreen
import java.io.File
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class MainViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    reelDays: ReelDayDao,
    private val settings: SettingsRepository,
    private val store: PackStore,
) : ViewModel() {
    val today = reelDays.total(LocalDate.now().toString()).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val limit = settings.dailyLimit.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsRepository.DEFAULT_LIMIT)
    val scene = settings.scene.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SceneRef.DEFAULT)
    val livingAlwaysOn = settings.livingAlwaysOn.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    // The picked scene's "Frames shown" (null: all of them)
    val framesShown = settings.sceneAndFrames.map { it.second }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    private val _packs = MutableStateFlow<List<InstalledPack>>(emptyList())
    val packs = _packs.asStateFlow()
    // The frames each installed frame pack can show, by local id
    private val _packFrames = MutableStateFlow<Map<String, FrameRange>>(emptyMap())
    val packFrames = _packFrames.asStateFlow()
    private val _pending = MutableStateFlow<PendingPack?>(null)
    val pending = _pending.asStateFlow()
    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()
    // The frame test scenes in this build (none in release)
    private val _labScenes = MutableStateFlow<List<LabScene>>(emptyList())
    val labScenes = _labScenes.asStateFlow()

    init {
        refreshPacks()
        viewModelScope.launch { _labScenes.value = withContext(Dispatchers.IO) { Scenes.labScenes(context) } }
    }

    // A scene ready to play in the preview dialog, showing the frames it shows over the reel apps
    suspend fun preview(ref: SceneRef, sizePx: Int): PreparedScene {
        val framesShown = settings.framesShown(ref)
        return withContext(Dispatchers.IO) { Scenes.prepare(context, ref, sizePx, store, framesShown) }
    }

    fun setFramesShown(frames: Int?) {
        viewModelScope.launch { settings.setFramesShown(settings.scene.first(), frames) }
    }

    fun refreshPacks() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val packs = store.list()
                _packFrames.value = packs.mapNotNull { pack -> store.scene(pack.localId)?.let { pack.localId to it.frameRange() } }.toMap()
                _packs.value = packs
            }
        }
    }

    fun setLivingAlwaysOn(on: Boolean) {
        viewModelScope.launch { settings.setLivingAlwaysOn(on) }
    }

    fun pickScene(ref: SceneRef) {
        viewModelScope.launch { settings.setScene(ref) }
    }

    fun changeLimit(by: Int) {
        viewModelScope.launch { settings.setDailyLimit(settings.dailyLimit.first() + by) }
    }

    fun dismissMessage() {
        _message.value = null
    }

    // A shared pack is untrusted: PackReader checks it fully before anything is installed
    fun importPack(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.use { PackReader.read(it) } }.getOrNull()
                    ?: PackRead.Rejected("couldn't open the file")
            }
            when (result) {
                is PackRead.Ok -> {
                    val pending = withContext(Dispatchers.IO) { PendingPack.of(result.pack) }
                    if (pending.broken != null) {
                        _message.value = "That isn't a pack DoomPet can use (${pending.broken} won't open)"
                    } else {
                        _pending.value = pending
                    }
                }
                is PackRead.Rejected -> _message.value = "That isn't a pack DoomPet can use (${result.reason})"
            }
        }
    }

    // Someone else's pack is installed only after the user has seen what it shows
    fun confirmImport(add: Boolean) {
        val pending = _pending.value ?: return
        _pending.value = null
        if (!add) return
        viewModelScope.launch {
            val installed = withContext(Dispatchers.IO) { store.install(pending.pack) }
            refreshPacks()
            settings.setScene(SceneRef.Installed(installed.localId))
        }
    }

    fun deletePack(localId: String) {
        viewModelScope.launch {
            if (scene.value == SceneRef.Installed(localId)) settings.setScene(SceneRef.DEFAULT)
            withContext(Dispatchers.IO) { store.delete(localId) }
            refreshPacks()
        }
    }

    // A .doompet in the app's cache, offered to other apps through FileProvider
    suspend fun exportPack(localId: String): Uri = withContext(Dispatchers.IO) {
        val pack = store.get(localId) ?: error("No pack")
        val dir = File(context.cacheDir, SHARED_DIR).apply { deleteRecursively(); mkdirs() }
        val safeName = pack.manifest.name.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().ifEmpty { "scene" }
        val file = File(dir, "$safeName.doompet")
        file.outputStream().use { store.export(localId, it) }
        FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }

    private companion object {
        const val SHARED_DIR = "shared"
    }
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels()
    private val trackingOn = mutableStateOf(false)
    private var building by mutableStateOf(false)

    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.importPack(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        handleOpenedFile(intent)
        openBuilderIfAsked(intent)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    if (building) {
                        BackHandler { building = false }
                        BuilderScreen(
                            onDone = { localId ->
                                building = false
                                model.refreshPacks()
                                if (localId != null) model.pickScene(SceneRef.Installed(localId))
                            },
                        )
                    } else {
                        val today by model.today.collectAsState()
                        val limit by model.limit.collectAsState()
                        val scene by model.scene.collectAsState()
                        val packs by model.packs.collectAsState()
                        val packFrames by model.packFrames.collectAsState()
                        val message by model.message.collectAsState()
                        val pending by model.pending.collectAsState()
                        val labScenes by model.labScenes.collectAsState()
                        val alwaysOn by model.livingAlwaysOn.collectAsState()
                        val framesShown by model.framesShown.collectAsState()
                        HomeScreen(
                            trackingOn = trackingOn.value,
                            today = today,
                            limit = limit,
                            scene = scene,
                            packs = packs,
                            packFrames = packFrames,
                            labScenes = labScenes,
                            preview = model::preview,
                            livingAlwaysOn = alwaysOn,
                            onLivingAlwaysOn = model::setLivingAlwaysOn,
                            framesShown = framesShown,
                            onFramesShown = model::setFramesShown,
                            message = message,
                            pending = pending,
                            onConfirmImport = model::confirmImport,
                            onDismissMessage = model::dismissMessage,
                            onPickScene = model::pickScene,
                            onTurnOn = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                            onChangeLimit = model::changeLimit,
                            onCreateScene = { building = true },
                            onImport = { importLauncher.launch(arrayOf("*/*")) },
                            onShare = ::share,
                            onDelete = model::deletePack,
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleOpenedFile(intent)
        openBuilderIfAsked(intent)
    }

    // Images shared in (ShareInActivity) wait on the builder's tray
    private fun openBuilderIfAsked(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_BUILDER, false) == true) building = true
    }

    // Android can turn the service off (updates, force stops), so this is checked on every return
    override fun onResume() {
        super.onResume()
        trackingOn.value = isServiceOn(this)
    }

    // A .doompet opened from another app (files, chat apps) lands here. Only content the sender shares
    // is read: no file:// paths (they could point into this app's own storage) and not this app's own
    // FileProvider.
    private fun handleOpenedFile(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val uri = intent.data ?: return
        if (uri.scheme != ContentResolver.SCHEME_CONTENT || uri.authority == "$packageName.files") return
        model.importPack(uri)
    }

    private fun share(localId: String) {
        lifecycleScope.launch {
            val uri = model.exportPack(localId)
            val send = Intent(Intent.ACTION_SEND)
                .setType(PACK_MIME)
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(send, "Share scene"))
        }
    }

    companion object {
        const val EXTRA_OPEN_BUILDER = "dev.vishnuv.realitycheck.OPEN_BUILDER"
        private const val PACK_MIME = "application/octet-stream"
    }
}

private fun isServiceOn(context: Context): Boolean {
    val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
    val ours = ComponentName(context, dev.vishnuv.realitycheck.service.ReelService::class.java).flattenToString()
    return enabled.split(':').any { it.equals(ours, ignoreCase = true) }
}
