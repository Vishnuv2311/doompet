package dev.vishnuv.realitycheck.ui

import android.content.ComponentName
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.cloud.Account
import dev.vishnuv.realitycheck.cloud.OurAi
import dev.vishnuv.realitycheck.cloud.Shop
import dev.vishnuv.realitycheck.cloud.canRedo
import dev.vishnuv.realitycheck.data.AppCount
import dev.vishnuv.realitycheck.data.PickedScene
import dev.vishnuv.realitycheck.data.ReelDayDao
import dev.vishnuv.realitycheck.data.SettingsRepository
import dev.vishnuv.realitycheck.data.ThemeMode
import dev.vishnuv.realitycheck.overlay.FrameRange
import dev.vishnuv.realitycheck.overlay.LabScene
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.overlay.SceneChoice
import dev.vishnuv.realitycheck.overlay.Scenes
import dev.vishnuv.realitycheck.overlay.frameRange
import dev.vishnuv.realitycheck.pack.InstalledPack
import dev.vishnuv.realitycheck.pack.PackRead
import dev.vishnuv.realitycheck.pack.PackReader
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.ui.builder.BuilderScreen
import dev.vishnuv.realitycheck.ui.builder.RedoScreen
import dev.vishnuv.realitycheck.ui.home.NightHome
import dev.vishnuv.realitycheck.ui.home.Today
import dev.vishnuv.realitycheck.ui.home.dayFlow
import dev.vishnuv.realitycheck.ui.home.millisToMidnight
import dev.vishnuv.realitycheck.ui.scenes.ImportDialogs
import dev.vishnuv.realitycheck.ui.scenes.ScenesScreen
import dev.vishnuv.realitycheck.ui.settings.SettingsScreen
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.isDark
import java.io.File
import java.time.ZonedDateTime
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MainViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    reelDays: ReelDayDao,
    private val settings: SettingsRepository,
    private val store: PackStore,
    private val ourAi: OurAi,
    account: Account,
    shop: Shop,
) : ViewModel() {
    // Bumped when the app comes back, so the day is read again after the phone slept through midnight
    private val resumes = MutableStateFlow(0)
    private val day = dayFlow(resumes) { ZonedDateTime.now() }
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0), replay = 1)
    // Today's rows, and their sum; null until Room and DataStore have answered, so a cold start doesn't
    // show 0 and a healthy pet that then dies on screen
    val perApp = day.flatMapLatest { reelDays.perApp(it) }.map<List<AppCount>, List<AppCount>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val today = perApp.map { rows -> rows?.sumOf { it.count } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val limit = settings.dailyLimit.map<Int, Int?> { it }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val scene = settings.scene.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SceneRef.DEFAULT)
    // null until DataStore has answered, so the first frame isn't drawn in a theme the user didn't pick
    val themeMode = settings.themeMode.map<ThemeMode, ThemeMode?> { it }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    // The picked scene and its edition (goes up when a pack under the same ref is replaced); null until
    // DataStore has answered, so the home never builds the default scene first
    val picked = settings.picked.map<PickedScene, PickedScene?> { it }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val livingAlwaysOn = settings.livingAlwaysOn.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    // The picked scene's "Frames shown" (null: all of them)
    val framesShown = settings.picked.map { it.framesShown }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    private val _packs = MutableStateFlow<List<InstalledPack>>(emptyList())
    val packs = _packs.asStateFlow()
    // Whether the installed packs have been listed yet
    private val _packsLoaded = MutableStateFlow(false)
    val packsLoaded = _packsLoaded.asStateFlow()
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
    // Whether the picked scene can have frames remade
    private val _canFix = MutableStateFlow(false)
    val canFix = _canFix.asStateFlow()

    init {
        refreshPacks()
        // Something paid for but not granted (the app closed mid-way) is redeemed at start, not only when
        // Settings shows the Our AI card
        viewModelScope.launch { account.user.map { it?.uid }.distinctUntilChanged().filterNotNull().collect { shop.refresh() } }
        viewModelScope.launch { settings.scene.collect { checkFixable(it) } }
        viewModelScope.launch { _labScenes.value = withContext(Dispatchers.IO) { Scenes.labScenes(context) } }
    }

    // Asks the server once, when a scene is picked or the screen comes back to it
    private suspend fun checkFixable(ref: SceneRef) {
        _canFix.value = false
        val localId = (ref as? SceneRef.Installed)?.localId ?: return
        val job = ourAi.jobFor(localId)?.let { ourAi.sceneJobNow(it) }
        _canFix.value = canRedo(job, job?.let { localId }, System.currentTimeMillis())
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
                _packsLoaded.value = true
            }
            checkFixable(settings.scene.first())
        }
    }

    fun resumed() {
        resumes.value++
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settings.setThemeMode(mode) }
    }

    fun setLivingAlwaysOn(on: Boolean) {
        viewModelScope.launch { settings.setLivingAlwaysOn(on) }
    }

    fun pickScene(ref: SceneRef) {
        viewModelScope.launch { settings.setScene(ref) }
    }

    fun setLimit(limit: Int) {
        viewModelScope.launch { settings.setDailyLimit(limit) }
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
            ourAi.forget(localId)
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
    // A route asked for from outside composition (an intent); the back stack takes it on the next frame
    private val requestedRoute = mutableStateOf<Route?>(null)

    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.importPack(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // After a rotation the intent is the one that started the activity; its route is already on the saved stack
        if (savedInstanceState == null) {
            handleOpenedFile(intent)
            openBuilderIfAsked(intent)
        }
        setContent {
            // Nothing is composed until the stored theme has arrived, or a forced Light or Dark would flash the phone's
            val storedMode by model.themeMode.collectAsStateWithLifecycle()
            val mode = storedMode ?: return@setContent
            val dark = mode.isDark()
            // The status and navigation bar icons follow the app's theme, not only the phone's
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                )
                // enableEdgeToEdge asks for a scrim behind an auto navigation bar; the home's doors sit under it
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
                onDispose {}
            }
            DoomPetTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize()) {
                    val stack = rememberSaveable(
                        saver = listSaver(
                            save = { it.map { route -> route.encode() } },
                            restore = { saved -> mutableStateListOf(*saved.map { Route.decode(it) }.toTypedArray()) },
                        ),
                    ) { mutableStateListOf<Route>(Route.Home) }
                    // Back pops; from Home it falls through and leaves the app
                    fun pop() {
                        if (stack.size > 1) {
                            val left = stack.removeAt(stack.lastIndex)
                            // A scene may have been made, fixed or deleted there
                            if (left is Route.Make || left is Route.Redo) model.refreshPacks()
                        }
                    }
                    // The current route is replaced by another (Make to Redo and back)
                    fun replaceTop(route: Route) {
                        stack[stack.lastIndex] = route
                    }
                    BackHandler(enabled = stack.size > 1) { pop() }
                    val requested = requestedRoute.value
                    LaunchedEffect(requested) {
                        if (requested == null) return@LaunchedEffect
                        requestedRoute.value = null
                        if (stack.lastOrNull() != requested) {
                            stack.clear()
                            stack.add(Route.Home)
                            stack.add(requested)
                        }
                    }
                    when (val current = stack.last()) {
                        is Route.Make -> BuilderScreen(
                            onDone = { localId ->
                                pop()
                                if (localId != null) model.pickScene(SceneRef.Installed(localId))
                            },
                            remaking = current.remaking,
                            onFixFrames = { localId ->
                                model.refreshPacks()
                                model.pickScene(SceneRef.Installed(localId))
                                replaceTop(Route.Redo(localId))
                            },
                            onImport = {
                                pop()
                                importLauncher.launch(arrayOf("*/*"))
                            },
                            onOpenSettings = { stack.add(Route.Settings) },
                            startOnYourAi = current.yourAi,
                        )
                        is Route.Redo -> RedoScreen(
                            localId = current.localId,
                            onDone = ::pop,
                            onRemakeWhole = { replaceTop(Route.Make(remaking = current.localId)) },
                            onOpenSettings = { stack.add(Route.Settings) },
                        )
                        Route.Settings -> {
                            SettingsScreen(
                                themeMode = mode,
                                onThemeMode = model::setThemeMode,
                                trackingOn = trackingOn.value,
                                onOpenAccessibility = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                                onBack = ::pop,
                            )
                        }
                        Route.Scenes -> {
                            val scene by model.scene.collectAsStateWithLifecycle()
                            val packs by model.packs.collectAsStateWithLifecycle()
                            val packFrames by model.packFrames.collectAsStateWithLifecycle()
                            val labScenes by model.labScenes.collectAsStateWithLifecycle()
                            val alwaysOn by model.livingAlwaysOn.collectAsStateWithLifecycle()
                            val framesShown by model.framesShown.collectAsStateWithLifecycle()
                            val canFix by model.canFix.collectAsStateWithLifecycle()
                            ScenesScreen(
                                scene = scene,
                                packs = packs,
                                packFrames = packFrames,
                                labScenes = labScenes,
                                preview = model::preview,
                                livingAlwaysOn = alwaysOn,
                                onLivingAlwaysOn = model::setLivingAlwaysOn,
                                framesShown = framesShown,
                                onFramesShown = model::setFramesShown,
                                onPickScene = model::pickScene,
                                onCreateScene = { stack.add(Route.Make()) },
                                onImport = { importLauncher.launch(arrayOf("*/*")) },
                                onShare = ::share,
                                onDelete = model::deletePack,
                                canFix = canFix,
                                onFix = { stack.add(Route.Redo(it)) },
                                onBack = ::pop,
                            )
                        }
                        Route.Home -> {
                            val picked by model.picked.collectAsStateWithLifecycle()
                            val packs by model.packs.collectAsStateWithLifecycle()
                            val packsLoaded by model.packsLoaded.collectAsStateWithLifecycle()
                            val labScenes by model.labScenes.collectAsStateWithLifecycle()
                            val count by model.today.collectAsStateWithLifecycle()
                            val limit by model.limit.collectAsStateWithLifecycle()
                            val perApp by model.perApp.collectAsStateWithLifecycle()
                            // Nothing is built until the stored pick, today's count and the limit are known: only
                            // the Surface's background shows for that moment
                            val pick = picked
                            val reels = count
                            val dailyLimit = limit
                            val rows = perApp
                            if (pick != null && reels != null && dailyLimit != null && rows != null) {
                                val today = Today(reels, dailyLimit, sceneName(pick.ref, packs, packsLoaded, labScenes), trackingOn.value)
                                // The countdown to midnight only shows while the pet is dead, and ticks only then
                                val lifecycle = LocalLifecycleOwner.current.lifecycle
                                val untilMidnight by produceState(millisToMidnight(ZonedDateTime.now()), today.dead) {
                                    if (!today.dead) return@produceState
                                    lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                                        while (true) {
                                            value = millisToMidnight(ZonedDateTime.now())
                                            delay(MIDNIGHT_TICK_MS)
                                        }
                                    }
                                }
                                // The stage is built again when the pick changes, or a replaced pack keeps its ref
                                val prepare: suspend (Int) -> PreparedScene? = remember(pick.ref, pick.edition) {
                                    { sizePx ->
                                        try {
                                            model.preview(pick.ref, sizePx)
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (e: Exception) {
                                            null
                                        }
                                    }
                                }
                                NightHome(
                                    today = today,
                                    perApp = rows,
                                    untilMidnight = untilMidnight,
                                    prepare = prepare,
                                    onOpenLimit = {},
                                    onTurnOn = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                                    onScenes = { stack.add(Route.Scenes) },
                                    onMake = { stack.add(Route.Make()) },
                                    onSettings = { stack.add(Route.Settings) },
                                    onSetLimit = model::setLimit,
                                )
                            }
                        }
                    }
                    // A pack opened from another app or picked in the builder is confirmed here, whatever screen is showing
                    val pending by model.pending.collectAsStateWithLifecycle()
                    val message by model.message.collectAsStateWithLifecycle()
                    ImportDialogs(pending, message, model::confirmImport, model::dismissMessage)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleOpenedFile(intent)
        openBuilderIfAsked(intent)
    }

    // Images shared in (ShareInActivity) wait on the builder's Your AI tab; a finished scene's notification opens Our AI
    private fun openBuilderIfAsked(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_BUILDER, false) == true) requestedRoute.value = Route.Make(yourAi = intent.getBooleanExtra(EXTRA_YOUR_AI, false))
    }

    // Android can turn the service off (updates, force stops), so this is checked on every return
    override fun onResume() {
        super.onResume()
        trackingOn.value = isServiceOn(this)
        model.resumed()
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
        const val EXTRA_YOUR_AI = "dev.vishnuv.realitycheck.YOUR_AI"
        private const val PACK_MIME = "application/octet-stream"
    }
}

// The picked scene's name: a built-in pet, an installed pack or a test scene
// A pack that is gone plays the cat, so it is named for the cat once the packs are listed
private fun sceneName(scene: SceneRef, packs: List<InstalledPack>, packsLoaded: Boolean, labScenes: List<LabScene>): String = when (scene) {
    is SceneRef.BuiltIn -> SceneChoice.from(scene).label
    is SceneRef.Installed -> packs.firstOrNull { it.localId == scene.localId }?.manifest?.name
        ?: if (packsLoaded) SceneChoice.CAT.label else "Your scene"
    is SceneRef.Lab -> labScenes.firstOrNull { it.id == scene.id }?.name ?: "Test scene"
}

private const val MIDNIGHT_TICK_MS = 60_000L

private fun isServiceOn(context: Context): Boolean {
    val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
    val ours = ComponentName(context, dev.vishnuv.realitycheck.service.ReelService::class.java).flattenToString()
    return enabled.split(':').any { it.equals(ours, ignoreCase = true) }
}
