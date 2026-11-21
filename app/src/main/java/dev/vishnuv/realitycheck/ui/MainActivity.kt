package dev.vishnuv.realitycheck.ui

import dev.vishnuv.realitycheck.util.ForeignReads
import dev.vishnuv.realitycheck.util.isSharedByAnotherApp
import dev.vishnuv.realitycheck.util.str
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import dev.vishnuv.realitycheck.BuildConfig
import dev.vishnuv.realitycheck.notes.PetNotes
import dev.vishnuv.realitycheck.widget.PetWidgets
import dev.vishnuv.realitycheck.remote.BLOCKED_REFRESH_MS
import dev.vishnuv.realitycheck.remote.RemoteConfigs
import dev.vishnuv.realitycheck.ui.update.UpdateRequiredScreen
import dev.vishnuv.realitycheck.ui.update.Updates
import dev.vishnuv.realitycheck.ui.home.CardFacts
import dev.vishnuv.realitycheck.ui.home.HomeCard
import dev.vishnuv.realitycheck.ui.home.HomeCardView
import dev.vishnuv.realitycheck.ui.home.homeCard
import dev.vishnuv.realitycheck.ui.home.goodMorningDue
import dev.vishnuv.realitycheck.ui.home.holdsReview
import dev.vishnuv.realitycheck.ui.home.endingOf
import dev.vishnuv.realitycheck.ui.settings.PermissionRow
import android.content.Context
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import dev.vishnuv.realitycheck.ui.scenes.ScenesViewModel
import dev.vishnuv.realitycheck.ui.scenes.CARD_PET_SIZE
import dev.vishnuv.realitycheck.ui.home.StageMotion
import dev.vishnuv.realitycheck.ui.components.rememberMotionOn
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.AnimatedContent
import androidx.lifecycle.DEFAULT_ARGS_KEY
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.MutableCreationExtras
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.feedback.FeedbackBox
import dev.vishnuv.realitycheck.feedback.unread
import dev.vishnuv.realitycheck.cloud.Account
import dev.vishnuv.realitycheck.cloud.OurAi
import dev.vishnuv.realitycheck.cloud.Shop
import dev.vishnuv.realitycheck.cloud.ShopNote
import dev.vishnuv.realitycheck.data.AppCount
import dev.vishnuv.realitycheck.data.LimitDayDao
import dev.vishnuv.realitycheck.data.PickedScene
import dev.vishnuv.realitycheck.data.ReelDayDao
import dev.vishnuv.realitycheck.data.SettingsRepository
import dev.vishnuv.realitycheck.data.ThemeMode
import dev.vishnuv.realitycheck.data.legacySetupFile
import dev.vishnuv.realitycheck.data.limitOn
import dev.vishnuv.realitycheck.data.readLegacySetup
import dev.vishnuv.realitycheck.data.toImport
import dev.vishnuv.realitycheck.overlay.FrameRange
import dev.vishnuv.realitycheck.overlay.LabScene
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.overlay.SceneChoice
import dev.vishnuv.realitycheck.overlay.Scenes
import dev.vishnuv.realitycheck.overlay.frameRange
import dev.vishnuv.realitycheck.pack.InstalledPack
import dev.vishnuv.realitycheck.pack.Pack
import dev.vishnuv.realitycheck.pack.PackProblem
import dev.vishnuv.realitycheck.pack.PackRead
import dev.vishnuv.realitycheck.pack.PackReader
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.ui.about.AboutScreen
import dev.vishnuv.realitycheck.ui.about.TalkScreen
import dev.vishnuv.realitycheck.ui.blockscreen.BlockEditorScreen
import dev.vishnuv.realitycheck.ui.builder.BuilderScreen
import dev.vishnuv.realitycheck.ui.builder.RedoScreen
import dev.vishnuv.realitycheck.ui.builder.SceneKitScreen
import dev.vishnuv.realitycheck.ui.components.LocalProblemPill
import dev.vishnuv.realitycheck.ui.components.ProblemPill
import dev.vishnuv.realitycheck.ui.components.ProblemPillHost
import dev.vishnuv.realitycheck.ui.shop.shopNoteText
import dev.vishnuv.realitycheck.util.text
import dev.vishnuv.realitycheck.ui.home.NightHome
import dev.vishnuv.realitycheck.ui.home.Today
import dev.vishnuv.realitycheck.ui.home.dayFlow
import dev.vishnuv.realitycheck.ui.home.stageMaxDp
import dev.vishnuv.realitycheck.ui.home.millisToMidnight
import dev.vishnuv.realitycheck.ui.home.sceneName
import dev.vishnuv.realitycheck.ui.onboarding.AccessibilityScreen
import dev.vishnuv.realitycheck.ui.onboarding.FirstScreen
import dev.vishnuv.realitycheck.ui.onboarding.HappyMoment
import dev.vishnuv.realitycheck.ui.onboarding.HappyMoments
import dev.vishnuv.realitycheck.ui.onboarding.ReviewHistory
import dev.vishnuv.realitycheck.ui.onboarding.LaunchFacts
import dev.vishnuv.realitycheck.ui.onboarding.PickScreen
import dev.vishnuv.realitycheck.ui.onboarding.WelcomeScreen
import dev.vishnuv.realitycheck.ui.onboarding.decideStart
import dev.vishnuv.realitycheck.ui.onboarding.welcomeCopy
import dev.vishnuv.realitycheck.ui.onboarding.exitAccessibility
import dev.vishnuv.realitycheck.ui.onboarding.guardStack
import dev.vishnuv.realitycheck.ui.onboarding.guide.GuideKind
import dev.vishnuv.realitycheck.ui.onboarding.guide.PermissionGuide
import dev.vishnuv.realitycheck.ui.onboarding.requestReview
import dev.vishnuv.realitycheck.ui.onboarding.reviewDue
import dev.vishnuv.realitycheck.ui.onboarding.startStack
import dev.vishnuv.realitycheck.ui.onboarding.withRequested
import dev.vishnuv.realitycheck.ui.record.RecordScreen
import dev.vishnuv.realitycheck.ui.scenes.ImportDialogs
import dev.vishnuv.realitycheck.ui.scenes.PickUndo
import dev.vishnuv.realitycheck.ui.scenes.PickUndoBar
import dev.vishnuv.realitycheck.ui.scenes.pickUndo
import dev.vishnuv.realitycheck.ui.scenes.SceneCarouselScreen
import dev.vishnuv.realitycheck.ui.scenes.SceneDetailScreen
import dev.vishnuv.realitycheck.ui.scenes.pickedPackMissing
import dev.vishnuv.realitycheck.ui.settings.accessibilityRow
import dev.vishnuv.realitycheck.limits.Access
import dev.vishnuv.realitycheck.ui.limits.AccessSheet
import dev.vishnuv.realitycheck.ui.limits.BlockActivity
import dev.vishnuv.realitycheck.ui.limits.LimitsScreen
import dev.vishnuv.realitycheck.ui.limits.usageAccessRow
import dev.vishnuv.realitycheck.ui.market.MarketDoorViewModel
import dev.vishnuv.realitycheck.ui.market.MarketScreen
import dev.vishnuv.realitycheck.ui.market.MarketSceneScreen
import dev.vishnuv.realitycheck.ui.share.ObituaryExporter
import dev.vishnuv.realitycheck.ui.share.clearable
import dev.vishnuv.realitycheck.ui.share.obituaryCard
import dev.vishnuv.realitycheck.ui.share.obituaryFailed
import dev.vishnuv.realitycheck.ui.share.obituaryShareTitle
import dev.vishnuv.realitycheck.ui.share.obituaryShareIntent
import dev.vishnuv.realitycheck.ui.settings.SettingsScreen
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import dev.vishnuv.realitycheck.ui.theme.ThemeMirror
import dev.vishnuv.realitycheck.ui.theme.darkFor
import dev.vishnuv.realitycheck.ui.theme.systemDark
import dev.vishnuv.realitycheck.ui.theme.windowBackground
import dev.vishnuv.realitycheck.ui.theme.isDark
import dev.vishnuv.realitycheck.util.PermissionUtils
import dev.vishnuv.realitycheck.util.Watch
import dev.vishnuv.realitycheck.util.bindGraceMs
import dev.vishnuv.realitycheck.util.settleWatch
import dev.vishnuv.realitycheck.service.ServiceLink
import java.io.File
import java.time.LocalDate
import java.time.ZonedDateTime
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.runInterruptible
import dev.vishnuv.realitycheck.stats.SceneSource
import dev.vishnuv.realitycheck.stats.Shareable
import dev.vishnuv.realitycheck.stats.StatEvent
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.ui.onboarding.guide.KeepRunningScreen
import dev.vishnuv.realitycheck.ui.onboarding.guide.brandOf
import dev.vishnuv.realitycheck.ui.onboarding.guide.stopsServices
import dev.vishnuv.realitycheck.stats.Stats
import dev.vishnuv.realitycheck.stats.screenName

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MainViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val reelDays: ReelDayDao,
    private val limitDays: LimitDayDao,
    private val settings: SettingsRepository,
    private val store: PackStore,
    private val ourAi: OurAi,
    account: Account,
    private val shop: Shop,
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
    val victimSize = settings.victimSize.map<Int, Int?> { it }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    suspend fun setVictimSize(percent: Int) = settings.setVictimSize(percent)

    val livingAlwaysOn = settings.livingAlwaysOn.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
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
    // Why the last file picked or opened won't open (a sheet says it in words, never the reader's reason)
    private val _importProblem = MutableStateFlow<PackProblem?>(null)
    val importProblem = _importProblem.asStateFlow()
    // A scene the user chose to add that couldn't be installed, kept for the pill's Try again
    private var failedAdd: Pack? = null
    private val _addFailed = Channel<Unit>(Channel.CONFLATED)
    val addFailed = _addFailed.receiveAsFlow()
    // The frame test scenes in this build (none in release)
    private val _labScenes = MutableStateFlow<List<LabScene>>(emptyList())
    val labScenes = _labScenes.asStateFlow()
    // Whether the test scenes have been listed yet
    private val _labLoaded = MutableStateFlow(false)
    val labLoaded = _labLoaded.asStateFlow()
    // What the shop last did ("Added 5 credits"), shown on whatever screen is open
    // Not while a packs sheet is open: it shows the message itself
    // "Adding your credits…" belongs to the open sheet only; no pill ever says it
    val shopMessage = combine(shop.message, shop.sheets) { message, sheets -> message.takeIf { sheets == 0 && it !is ShopNote.Adding } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // The first screen of this launch, decided once. Its writes are made before it's emitted, so nothing is
    // composed until the stored flags agree with it. null until then.
    val start: StateFlow<FirstScreen?> = flow {
        val prefs = settings.firstLaunch.first()
        val serviceOn = PermissionUtils.isReelServiceEnabled(context)
        // The first release's file is read only while the one-time check can still use it
        val legacy = if (!prefs.done && !prefs.checked && !serviceOn) readLegacySetup(legacySetupFile(context.filesDir)) else null
        val decision = decideStart(LaunchFacts(prefs.done, prefs.checked, serviceOn, legacy?.completed == true, prefs.touched))
        if (decision.importLegacy && legacy != null) settings.importLegacy(legacy.toImport())
        // finishOnboarding also marks the check as run, in the same edit
        if (decision.finish) settings.finishOnboarding(LocalDate.now().toString())
        else if (decision.markChecked) settings.markChecked()
        emit(decision.screen)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // Read only once start has made its writes, so the first value is never a stale "not done"
    val onboardingDone: StateFlow<Boolean?> = start.filterNotNull()
        .flatMapLatest { settings.firstLaunch.map { it.done }.distinctUntilChanged() }
        .map<Boolean, Boolean?> { it }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        refreshPacks()
        // A scene picked from the market is installed by the market's own models: list it as soon as it is picked, so
        // Scenes has its card and opens on it. The first listing above covers the scene picked at start.
        viewModelScope.launch {
            settings.scene.distinctUntilChanged().collect { ref ->
                if (_packsLoaded.value && pickedPackMissing(ref, _packs.value)) refreshPacks()
            }
        }
        // The first hit of the day can bring the notification card while Home is open
        viewModelScope.launch { today.filterNotNull().map { it >= 1 }.distinctUntilChanged().collect { refreshCard() } }
        // Something paid for but not granted (the app closed mid-way) is redeemed at start, not only when
        // Settings shows the Our AI card
        viewModelScope.launch { account.user.map { it?.uid }.distinctUntilChanged().filterNotNull().collect { shop.refresh() } }
        viewModelScope.launch {
            _labScenes.value = withContext(Dispatchers.IO) { Scenes.labScenes(context) }
            _labLoaded.value = true
        }
    }

    // A scene ready to play in the preview dialog, showing the frames it shows over the reel apps
    suspend fun preview(ref: SceneRef, sizePx: Int): PreparedScene {
        val framesShown = settings.framesShown(ref)
        return withContext(Dispatchers.IO) { Scenes.prepare(context, ref, sizePx, store, framesShown) }
    }

    fun refreshPacks() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val packs = store.list()
                _packFrames.value = packs.mapNotNull { pack -> store.scene(pack.localId)?.let { pack.localId to it.frameRange() } }.toMap()
                _packs.value = packs
                _packsLoaded.value = true
            }
        }
    }

    fun resumed() {
        resumes.value++
        refreshCard()
        // A purchase whose credits didn't arrive is tried again (the process outlives many visits)
        shop.onReturn()
    }

    // Home's one card (HomeCards): asked once each, answers kept in their own prefs
    private val cardPrefs by lazy { context.getSharedPreferences(CARD_PREFS, Context.MODE_PRIVATE) }
    private val _card = MutableStateFlow<HomeCard?>(null)
    val card = _card.asStateFlow()

    fun refreshCard() {
        viewModelScope.launch {
            _card.value = try {
                withContext(Dispatchers.IO) { homeCard(cardFacts()) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }
    }

    private suspend fun cardFacts(): CardFacts {
        val now = LocalDate.now()
        val todayIso = now.toString()
        val yesterday = now.minusDays(1).toString()
        val limit = settings.dailyLimit.first()
        val count = reelDays.totalNow(todayIso)
        val first = settings.firstLaunch.first()
        val deadNow = Today(count, limit, "", true).dead
        val yesterdayCount = reelDays.totalNow(yesterday)
        val yesterdayLimit = limitOn(yesterday, limitDays.all().first(), limit, todayIso)
        val watching = PermissionUtils.isReelServiceEnabled(context)
        val (asks, lastAsk) = settings.reviewAsks()
        return CardFacts(
            onboarded = first.done,
            deadNow = deadNow,
            hitToday = count >= 1,
            notesNeedAsking = Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED,
            notesAsked = cardPrefs.getBoolean(NOTES_ASKED, false),
            canPinWidget = PetWidgets.canPin(context),
            hasWidget = PetWidgets.hasWidgets(context),
            widgetOffered = cardPrefs.getBoolean(WIDGET_OFFERED, false),
            yesterdayCount = yesterdayCount,
            yesterdayLimit = yesterdayLimit,
            watching = watching,
            keepNeeded = stopsServices(brandOf(Build.MANUFACTURER)),
            keepAsked = cardPrefs.getBoolean(KEEP_ASKED, false),
            reviewDue = first.done && reviewDue(
                moment = HappyMoment.SURVIVED_DAY,
                firstDay = first.firstDay?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
                today = now,
                history = ReviewHistory(asks, lastAsk?.let { runCatching { LocalDate.parse(it) }.getOrNull() }),
                yesterdayCount = yesterdayCount,
                limit = yesterdayLimit,
                deadNow = deadNow,
                watching = watching,
            ),
            reviewAskedToday = lastAsk == todayIso,
        )
    }

    // Whether the pet says "Made it through yesterday." on this Home (goodMorningDue); a yes is recorded as today's
    // in the same edit. Yesterday is judged by its own limit, as the review ask is.
    suspend fun claimGoodMorning(): Boolean {
        val now = LocalDate.now()
        val todayIso = now.toString()
        val yesterday = now.minusDays(1).toString()
        val limit = settings.dailyLimit.first()
        val onboarded = settings.firstLaunch.first().done
        val yesterdayCount = reelDays.totalNow(yesterday)
        val yesterdayLimit = limitOn(yesterday, limitDays.all().first(), limit, todayIso)
        val deadNow = Today(reelDays.totalNow(todayIso), limit, "", true).dead
        return settings.claimGoodMorning(todayIso) { lastDay ->
            goodMorningDue(onboarded, now, lastDay?.let { runCatching { LocalDate.parse(it) }.getOrNull() }, yesterdayCount, yesterdayLimit, deadNow)
        }
    }

    // Either answer is final: the card never comes back. A yes to the widget asks the launcher to place it.
    fun answerCard(card: HomeCard, yes: Boolean) {
        _card.value = null
        val key = when (card) {
            HomeCard.KEEP -> KEEP_ASKED
            HomeCard.NOTES -> NOTES_ASKED
            HomeCard.WIDGET -> WIDGET_OFFERED
        }
        cardPrefs.edit().putBoolean(key, true).apply()
        Stats.log(StatEvent.HomeCardAnswered(card.stat, yes))
        if (card == HomeCard.WIDGET && yes) PetWidgets.requestPin(context)
    }

    suspend fun finishOnboarding() {
        val wasDone = settings.firstLaunch.first().done
        settings.finishOnboarding(LocalDate.now().toString())
        if (!wasDone) Stats.log(StatEvent.OnboardingDone)
    }

    // Whether to ask for a Play review now, after this happy moment; a yes is recorded as the ask in the same
    // edit (reviewDue holds the rule). Never during onboarding. Yesterday is judged by its own limit when
    // limit_days has one.
    suspend fun reviewDueNow(moment: HappyMoment, watching: Boolean): Boolean {
        val prefs = settings.firstLaunch.first()
        if (!prefs.done) return false
        val now = LocalDate.now()
        val todayIso = now.toString()
        val yesterday = now.minusDays(1).toString()
        val limit = settings.dailyLimit.first()
        val yesterdayLimit = limitOn(yesterday, limitDays.all().first(), limit, todayIso)
        val yesterdayCount = reelDays.totalNow(yesterday)
        val deadNow = Today(reelDays.totalNow(todayIso), limit, "", watching).dead
        val firstDay = prefs.firstDay?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        return settings.claimReviewAsk(todayIso) { asks, lastDay ->
            reviewDue(
                moment = moment,
                firstDay = firstDay,
                today = now,
                history = ReviewHistory(asks, lastDay?.let { runCatching { LocalDate.parse(it) }.getOrNull() }),
                yesterdayCount = yesterdayCount,
                limit = yesterdayLimit,
                deadNow = deadNow,
                watching = watching,
            )
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settings.setThemeMode(mode) }
    }

    fun setLivingAlwaysOn(on: Boolean) {
        viewModelScope.launch { settings.setLivingAlwaysOn(on) }
    }

    // What "Use this scene" can take back, for a few seconds
    private val _pickUndo = MutableStateFlow<PickUndo?>(null)
    val undoablePick = _pickUndo.asStateFlow()

    // The Scenes screen's and a scene's page's Use this scene
    fun useScene(ref: SceneRef) {
        _pickUndo.value = pickUndo(picked.value?.ref, ref)
        pickScene(ref)
    }

    fun undoPick() {
        val undo = _pickUndo.value ?: return
        _pickUndo.value = null
        pickScene(undo.previous)
    }

    fun dismissPickUndo() {
        _pickUndo.value = null
    }

    fun pickScene(ref: SceneRef, from: SceneSource = SceneSource.LIST) {
        viewModelScope.launch { settings.setScene(ref) }
        Stats.log(StatEvent.ScenePicked(ref, from))
    }

    fun setLimit(limit: Int) {
        viewModelScope.launch { settings.setDailyLimit(limit) }
    }

    fun dismissImportProblem() {
        _importProblem.value = null
    }

    fun dismissShopMessage() {
        shop.dismissMessage()
    }

    // A shared pack is untrusted: PackReader checks it fully before anything is installed
    fun importPack(uri: Uri) {
        viewModelScope.launch {
            // Another app's provider may never answer: the read gives up after IMPORT_TIMEOUT_MS
            val result = withContext(Dispatchers.IO) {
                withTimeoutOrNull(IMPORT_TIMEOUT_MS) {
                    runInterruptible(ForeignReads) {
                        runCatching { context.contentResolver.openInputStream(uri)?.use { PackReader.read(it) } }.getOrNull()
                    }
                } ?: PackRead.Rejected("couldn't open the file", PackProblem.DAMAGED)
            }
            when (result) {
                is PackRead.Ok -> {
                    val pending = withContext(Dispatchers.IO) { PendingPack.of(result.pack) }
                    // A frame that won't decode for the preview is a damaged picture
                    if (pending.broken != null) _importProblem.value = PackProblem.PICTURE else _pending.value = pending
                }
                is PackRead.Rejected -> _importProblem.value = result.problem
            }
        }
    }

    // Someone else's pack is installed only after the user has seen what it shows
    fun confirmImport(add: Boolean) {
        val pending = _pending.value ?: return
        _pending.value = null
        if (!add) return
        addPack(pending.pack)
    }

    // The pill's Try again after an add that failed
    fun retryAdd() {
        val pack = failedAdd ?: return
        failedAdd = null
        addPack(pack)
    }

    private fun addPack(pack: Pack) {
        viewModelScope.launch {
            val installed = try {
                withContext(Dispatchers.IO) { store.install(pack) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Stats.error("imported scene not added", e)
                failedAdd = pack
                _addFailed.trySend(Unit)
                return@launch
            }
            refreshPacks()
            settings.setScene(SceneRef.Installed(installed.localId))
            Stats.log(StatEvent.ScenePicked(SceneRef.Installed(installed.localId), SceneSource.IMPORT))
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

    // Whether a scene with this local id is installed (an id from an intent is anyone's words)
    suspend fun isInstalled(localId: String): Boolean = withContext(Dispatchers.IO) { store.get(localId) != null }

    // A .doompet in the app's cache, offered to other apps through FileProvider
    suspend fun exportPack(localId: String): Uri = withContext(Dispatchers.IO) {
        val pack = store.get(localId) ?: error("No pack")
        val dir = File(context.cacheDir, SHARED_DIR).apply { mkdirs() }
        // An obituary card that a chat app hasn't read yet stays
        clearable(dir.list().orEmpty().toList(), "", ".doompet", keep = null).forEach { File(dir, it).delete() }
        val file = File(dir, safePackName(pack.manifest.name) + ".doompet")
        file.outputStream().use { store.export(localId, it) }
        FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }

    // The file name a saved copy is offered under
    suspend fun packFileName(localId: String): String = withContext(Dispatchers.IO) {
        val pack = store.get(localId) ?: error("No pack")
        safePackName(pack.manifest.name) + ".doompet"
    }

    // A copy of the scene written where the user chose (Downloads, Drive): it outlives an uninstall or a new phone
    suspend fun savePack(localId: String, to: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val out = context.contentResolver.openOutputStream(to, "wt") ?: return@withContext false
            out.use { store.export(localId, it) }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Stats.error("scene not saved to phone", e)
            false
        }
    }

    private companion object {
        const val SHARED_DIR = "shared"
        const val CARD_PREFS = "home_cards"
        const val NOTES_ASKED = "notes_asked"
        const val WIDGET_OFFERED = "widget_offered"
        const val KEEP_ASKED = "keep_asked"
    }
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels()

    // This activity is exported, and Android would hand the starting intent's extras to every ViewModel as its
    // saved state's defaults: another app could then plant a block editor draft, or crash the app (and the reel
    // service with it) with an extra that can't be read. No ViewModel takes anything from the intent; followIntent
    // reads what DoomPet's own notices send.
    override val defaultViewModelCreationExtras: CreationExtras
        get() = MutableCreationExtras(super.defaultViewModelCreationExtras).apply { set(DEFAULT_ARGS_KEY, Bundle.EMPTY) }
    private val trackingOn = mutableStateOf(false)
    // Listed as on, but the service isn't running: the phone stopped it (ServiceLink). Set after Android has had a
    // moment to connect it, cleared the moment it connects.
    private val trackingStopped = mutableStateOf(false)
    private var watchCheck: Job? = null
    private val usageOn = mutableStateOf(false)
    // Goes up on every resume, for what's checked when the user comes back (a grant made in Settings, the review)
    private val resumes = mutableIntStateOf(0)
    // A route asked for from outside composition (an intent); the back stack takes it on the next frame
    private val requestedRoute = mutableStateOf<Route?>(null)
    @Inject lateinit var obituaryExporter: ObituaryExporter
    @Inject lateinit var happyMoments: HappyMoments
    @Inject lateinit var remote: RemoteConfigs
    @Inject lateinit var feedback: FeedbackBox
    private val updates = Updates(this)
    // Quick failures (a save, a share) for whatever screen is showing
    private val pill = ProblemPill()
    // One card is written at a time
    private val obituaryBusy = mutableStateOf(false)

    // Home's notification card: Android's own ask follows the pet's
    private val notesPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        Stats.log(StatEvent.NotesAllowed(allowed))
        model.refreshCard()
    }

    // "Save to phone": the scene waiting for the user to pick where its copy goes (kept through process death)
    private var savingPack: String? = null
    private val saveLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument(PACK_MIME)) { uri ->
        val localId = savingPack ?: return@registerForActivityResult
        savingPack = null
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val saved = model.savePack(localId, uri)
            if (saved) {
                Toast.makeText(this@MainActivity, R.string.scene_saved, Toast.LENGTH_SHORT).show()
            } else {
                pill.show(str(R.string.scene_not_saved), str(R.string.problem_try_again)) { saveToPhone(localId) }
            }
        }
    }

    private fun saveToPhone(localId: String) {
        lifecycleScope.launch {
            val name = runCatching { model.packFileName(localId) }.getOrNull() ?: return@launch
            savingPack = localId
            try {
                saveLauncher.launch(name)
            } catch (e: android.content.ActivityNotFoundException) {
                savingPack = null
                pill.show(str(R.string.scene_not_saved))
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        savingPack?.let { outState.putString(SAVING_PACK, it) }
        outState.putBoolean(IMPORT_LEAVES_BUILDER, importLeavesBuilder)
    }

    // The builder's Import: its screens stay under the file picker, and leave only once the picked scene is added
    // (kept through process death)
    private var importLeavesBuilder = false
    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.importPack(uri) else importLeavesBuilder = false
    }

    private fun pickPack(leavesBuilder: Boolean) {
        importLeavesBuilder = leavesBuilder
        importLauncher.launch(arrayOf("*/*"))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // The stored theme is read from its mirror (no blocking), so the bars and the window are right before Compose draws
        val startDark = ThemeMirror.read(this).darkFor(systemDark(resources.configuration))
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { startDark },
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { startDark },
        )
        super.onCreate(savedInstanceState)
        savingPack = savedInstanceState?.getString(SAVING_PACK)
        importLeavesBuilder = savedInstanceState?.getBoolean(IMPORT_LEAVES_BUILDER) == true
        window.setBackgroundDrawable(ColorDrawable(windowBackground(startDark)))
        // After a rotation the intent is the one that started the activity; its route is already on the saved stack.
        // Reopened from Recents after Back closed it, Android starts it again with that same old intent; nothing new was asked.
        if (followsStartIntent(savedInstanceState != null, intent?.flags ?: 0)) followIntent(intent)
        // Update on both connection and disconnection, including while this activity stays visible.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                ServiceLink.connected.collect { refreshWatch() }
            }
        }
        // A scene the user chose to add that couldn't be installed
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.addFailed.collect {
                    pill.show(str(R.string.import_add_failed), str(R.string.problem_try_again)) { model.retryAdd() }
                }
            }
        }
        // Play's review, after a happy moment: once the screen has settled, and only if the app is still in front.
        // One at a time, so two moments at once ask once. One ask per visit: it waits while Home shows a card that
        // keeps the app working (holdsReview); the moment is dropped, not counted.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                happyMoments.moments.collect { moment ->
                    delay(REVIEW_SETTLE_MS)
                    if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@collect
                    if (holdsReview(model.card.value)) return@collect
                    if (model.reviewDueNow(moment, trackingOn.value && !trackingStopped.value)) {
                        // The widget card waits for the rest of a day a review was asked for
                        model.refreshCard()
                        requestReview(this@MainActivity)
                    }
                }
            }
        }
        setContent {
            // Nothing is composed until the stored theme has arrived, or a forced Light or Dark would flash the phone's,
            // and until the first screen is decided, so a cold start never shows Home and then Welcome, or the reverse
            val storedMode by model.themeMode.collectAsStateWithLifecycle()
            val start by model.start.collectAsStateWithLifecycle()
            val onboardingDone by model.onboardingDone.collectAsStateWithLifecycle()
            val mode = storedMode ?: return@setContent
            val firstScreen = start ?: return@setContent
            val done = onboardingDone ?: return@setContent
            val dark = mode.isDark()
            // Keeps the mirror current, and fills it on the first start after this update
            LaunchedEffect(mode) { ThemeMirror.write(applicationContext, mode) }
            // The status and navigation bar icons follow the app's theme, not only the phone's
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                )
                // enableEdgeToEdge asks for a scrim behind an auto navigation bar; the home's doors sit under it
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
                window.setBackgroundDrawable(ColorDrawable(windowBackground(dark)))
                onDispose {}
            }
            // Below config/app's floor nothing else is shown (RemoteConfigs, Updates)
            val appConfig by remote.app.collectAsStateWithLifecycle()
            if (appConfig.mustUpdate(BuildConfig.VERSION_CODE)) {
                // While it shows, a floor corrected on the server lifts it within a minute (RemoteConfigs.refreshDue)
                LaunchedEffect(Unit) {
                    lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                        while (true) {
                            remote.refresh()
                            delay(BLOCKED_REFRESH_MS)
                        }
                    }
                }
                DoomPetTheme(darkTheme = dark) {
                    Surface(Modifier.fillMaxSize()) { UpdateRequiredScreen { lifecycleScope.launch { updates.startRequired() } } }
                }
                return@setContent
            }
            // The pet's flight between Home and Scenes, and Home's stage it starts from (PetFlight)
            val petFlight = remember { PetFlight() }
            val homeStage = remember { StageMotion().also { stage -> stage.hide = { petFlight.hidesHome } } }
            DoomPetTheme(darkTheme = dark) {
                // Quick failures on any screen show in the pill at the bottom (ui/components/Problems.kt)
                CompositionLocalProvider(LocalProblemPill provides pill, LocalPetFlight provides petFlight) {
                Surface(Modifier.fillMaxSize()) {
                    val motionOn = rememberMotionOn()
                    // Activity-wide, the same one Scenes uses: its stills are what the pet lands as
                    val scenesModel = hiltViewModel<ScenesViewModel>()
                    val cardPx = with(LocalDensity.current) { CARD_PET_SIZE.roundToPx() }
                    val stack = rememberSaveable(
                        saver = listSaver(
                            save = { it.map { route -> route.encode() } },
                            // A stack saved before onboarding ended can't reopen it after process death
                            restore = { saved -> mutableStateListOf(*guardStack(saved.map { Route.decode(it) }, done).toTypedArray()) },
                        ),
                    ) { mutableStateListOf(*startStack(firstScreen).toTypedArray()) }
                    fun setStack(routes: List<Route>) {
                        if (stack.toList() == routes) return
                        stack.clear()
                        stack.addAll(routes)
                    }
                    // Once onboarding ends, its screens leave the live stack too
                    LaunchedEffect(done) {
                        if (done) setStack(guardStack(stack.toList(), true))
                    }
                    // The scene whose page was opened from Scenes, so the row comes back to it
                    var scenesFocus by rememberSaveable { mutableStateOf<String?>(null) }
                    // One more each time the market is opened: a new visit, which opens on Hot. A rotation, or back
                    // from a page opened from the market, keeps the visit and its sort.
                    var marketVisit by rememberSaveable { mutableIntStateOf(0) }
                    // Back pops; from Home it falls through and leaves the app
                    fun pop() {
                        if (stack.size > 1) {
                            // Back from Scenes to Home: the pet flies home from its card
                            if (stack.last() == Route.Scenes && stack[stack.lastIndex - 1] == Route.Home) {
                                model.picked.value?.ref?.let { ref -> petFlight.toHome(ref, homeStage, scenesModel.peekStill(ref, cardPx), motionOn) }
                            }
                            val left = stack.removeAt(stack.lastIndex)
                            if (left == Route.Scenes) scenesFocus = null
                            // A scene may have been made, fixed or deleted there
                            if (left is Route.Make || left is Route.Redo || left is Route.SceneDetail) model.refreshPacks()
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
                        // Before onboarding ends it goes on top of it, so back returns there
                        setStack(withRequested(stack.toList(), requested, model.onboardingDone.value == true))
                    }
                    val resumed = resumes.intValue
                    // Accessibility turned on while away (through the guide or by hand): its screen leaves by itself
                    // Also when the screen arrives with it already on, so it never asks for a grant already given
                    val topNow = stack.lastOrNull()
                    LaunchedEffect(resumed, topNow) {
                        val screen = topNow as? Route.Accessibility ?: return@LaunchedEffect
                        // Stopped by Android it still reads as on: that screen leaves only by its buttons
                        if (!trackingOn.value || screen.stopped) return@LaunchedEffect
                        if (screen.firstRun) model.finishOnboarding()
                        if (stack.lastOrNull() == screen) setStack(exitAccessibility(stack.toList(), screen.firstRun))
                    }
                    // Home after a survived day is one of the happy moments (reviewDue holds the rest of the rule)
                    val top = stack.last()
                    // One screen view per screen shown: keyed on the name, so a route's ids never reach it
                    val screenNow = screenName(top)
                    LaunchedEffect(screenNow) { Stats.screen(screenNow, "MainActivity") }
                    // A pill's action belongs to the screen that showed it (its launchers, its callbacks): leaving
                    // that screen takes the pill too
                    LaunchedEffect(top) { pill.hide() }
                    var greet by remember { mutableStateOf(false) }
                    // The first Home of a good morning, the pet says so first (NightHome's greet), and the moment
                    // follows its bubble: nothing is asked while it is up.
                    LaunchedEffect(top, resumed) {
                        if (top != Route.Home) {
                            greet = false
                            return@LaunchedEffect
                        }
                        if (greet) return@LaunchedEffect
                        if (model.claimGoodMorning()) greet = true else happyMoments.happened(HappyMoment.SURVIVED_DAY)
                    }
                    // Each screen fades in over the one it replaces (owner's pick C, 2026-11-10). Keyed by depth and
                    // kind, so a route changed in place (Limits opening an app, Make to Redo keeps its depth but not
                    // its kind) keeps its screen when only its arguments change.
                    AnimatedContent(
                        targetState = stack.size to stack.last(),
                        contentKey = { (depth, route) -> depth to route::class },
                        transitionSpec = {
                            if (motionOn) fadeIn(tween(SCREEN_IN_MS, delayMillis = SCREEN_IN_DELAY_MS)) togetherWith fadeOut(tween(SCREEN_OUT_MS))
                            else EnterTransition.None togetherWith ExitTransition.None
                        },
                        label = "screens",
                    ) { (_, route) ->
                    when (val current = route) {
                        is Route.Make -> BuilderScreen(
                            onDone = { localId ->
                                pop()
                                if (localId != null) {
                                    model.pickScene(SceneRef.Installed(localId), SceneSource.MADE)
                                    happyMoments.happened(HappyMoment.SCENE_MADE)
                                }
                            },
                            remaking = current.remaking,
                            onFixFrames = { localId ->
                                model.refreshPacks()
                                model.pickScene(SceneRef.Installed(localId), SceneSource.MADE)
                                replaceTop(Route.Redo(localId))
                            },
                            onImport = { pickPack(leavesBuilder = true) },
                            onDeleteScene = { localId ->
                                pop()
                                model.deletePack(localId)
                            },
                            startOnYourAi = current.yourAi,
                            fromListing = current.fromListing,
                            pickPhoto = current.pickPhoto,
                            // Make leaves composition under the guide, so the tab it comes back to is kept in its route.
                            // The photo picker was asked for on the way in, not on the way back.
                            onSceneKit = {
                                replaceTop(current.copy(yourAi = true, pickPhoto = false))
                                stack.add(Route.SceneKit)
                            },
                        )
                        Route.SceneKit -> SceneKitScreen(
                            onBack = ::pop,
                            onImport = { pickPack(leavesBuilder = true) },
                        )
                        is Route.Redo -> RedoScreen(
                            localId = current.localId,
                            onDone = ::pop,
                            onRemakeWhole = { replaceTop(Route.Make(remaking = current.localId)) },
                        )
                        Route.Settings -> {
                            val picked by model.picked.collectAsStateWithLifecycle()
                            val packs by model.packs.collectAsStateWithLifecycle()
                            val packsLoaded by model.packsLoaded.collectAsStateWithLifecycle()
                            val labScenes by model.labScenes.collectAsStateWithLifecycle()
                            val name = picked?.let { sceneName(it.ref, packs, packsLoaded, labScenes) } ?: SceneChoice.DEFAULT.label
                            // Turning the service off needs no disclosure; turning it on always goes through it
                            // Stopped: the disclosure first, then the guide to turn it off and on (as the tracking notice does)
                            val openAccessibility: () -> Unit = {
                                when {
                                    trackingStopped.value -> stack.add(Route.Accessibility(false, stopped = true))
                                    trackingOn.value -> PermissionUtils.launchAccessibilitySettings(this@MainActivity)
                                    else -> stack.add(Route.Accessibility(false))
                                }
                            }
                            var usageSheet by rememberSaveable { mutableStateOf(false) }
                            // Read again on every return, like the other rows (both change in Android's settings or the launcher)
                            val back = resumes.intValue
                            val feedbackChat by feedback.chat.collectAsStateWithLifecycle()
                            val notesOn = remember(back) { PetNotes.allowed(this@MainActivity) }
                            val widgetOn = remember(back) { PetWidgets.hasWidgets(this@MainActivity) }
                            SettingsScreen(
                                themeMode = mode,
                                onThemeMode = model::setThemeMode,
                                permissions = listOf(
                                    accessibilityRow(trackingOn.value, name, stopped = trackingOn.value && trackingStopped.value, onOpen = openAccessibility),
                                    // Off: the explanation first. On: straight to the guide, to check or turn it off
                                    usageAccessRow(usageOn.value) {
                                        if (usageOn.value) PermissionGuide.open(this@MainActivity, GuideKind.USAGE, showCard = false) else usageSheet = true
                                    },
                                    // Android's page for the app's notifications, where each kind (channel) can be turned off
                                    PermissionRow(str(R.string.settings_notifications), str(R.string.main_activity_morning_report_heads_up_tracking), notesOn) { startActivity(PetNotes.settingsIntent(this@MainActivity)) },
                                ) + listOfNotNull(
                                    // On once Android lets DoomPet use the battery without restrictions; the maker's own
                                    // switches (autostart, Recents lock) can't be read, so the row opens the steps either way
                                    PermissionRow(
                                        getString(R.string.keep_row_title),
                                        getString(R.string.keep_row_subtitle),
                                        remember(back) { batteryUnrestricted(this@MainActivity) },
                                    ) { stack.add(Route.KeepRunning) },
                                    // Only where the launcher can place it; with one there, the row just says so
                                    PermissionRow(str(R.string.main_activity_home_screen_widget), str(R.string.main_activity_on_your_home_screen, name), widgetOn) {
                                        if (!widgetOn) PetWidgets.requestPin(this@MainActivity)
                                    }.takeIf { PetWidgets.canPin(this@MainActivity) },
                                ),
                                onBack = ::pop,
                                unreadReplies = feedbackChat.unread(),
                                onTalk = { stack.add(Route.Talk) },
                                onAbout = { stack.add(Route.About) },
                            )
                            // The same explanation as when a limit is saved, before the guide
                            if (usageSheet) {
                                AccessSheet(
                                    access = Access.USAGE,
                                    app = "your apps",
                                    onGo = {
                                        usageSheet = false
                                        PermissionGuide.open(this@MainActivity, GuideKind.USAGE, showCard = false)
                                    },
                                    onDismiss = { usageSheet = false },
                                )
                            }
                        }
                        Route.Record -> RecordScreen(onBack = ::pop)
                        Route.KeepRunning -> KeepRunningScreen(onBack = ::pop)
                        Route.About -> AboutScreen(repoUrl = appConfig.repoUrl, onBack = ::pop, modifier = Modifier.fillMaxSize())
                        Route.Talk -> TalkScreen(onBack = ::pop, modifier = Modifier.fillMaxSize())
                        Route.Market -> {
                            val scene by model.scene.collectAsStateWithLifecycle()
                            val count by model.today.collectAsStateWithLifecycle()
                            val limit by model.limit.collectAsStateWithLifecycle()
                            MarketScreen(
                                count = count ?: 0,
                                limit = limit ?: SettingsRepository.DEFAULT_LIMIT,
                                inUse = scene,
                                visit = marketVisit,
                                onOpen = { stack.add(Route.MarketScene(it)) },
                                onMakeItMine = { listing, way -> stack.add(way.route(listing.id)) },
                                onMake = { stack.add(Route.Make()) },
                                onBack = ::pop,
                            )
                        }
                        is Route.MarketScene -> {
                            val scene by model.scene.collectAsStateWithLifecycle()
                            val count by model.today.collectAsStateWithLifecycle()
                            val limit by model.limit.collectAsStateWithLifecycle()
                            MarketSceneScreen(
                                listingId = current.listingId,
                                count = count ?: 0,
                                limit = limit ?: SettingsRepository.DEFAULT_LIMIT,
                                inUse = scene,
                                onMakeItMine = { listing, way -> stack.add(way.route(listing.id)) },
                                onBack = ::pop,
                            )
                        }
                        // Saved or not, it goes back to the app's limit sheet, which shows the new preview
                        is Route.BlockEditor -> BlockEditorScreen(
                            packageName = current.packageName,
                            limitToSave = current.limitToSave,
                            shared = current.shared,
                            onFinish = { savedLimit -> setStack(leaveBlockEditor(stack.toList(), current.packageName, savedLimit)) },
                        )
                        is Route.Limits -> LimitsScreen(
                            accessibilityOn = trackingOn.value,
                            openApp = current.open,
                            askAccess = current.askAccess,
                            onOpenAppConsumed = { replaceTop(Route.Limits()) },
                            onOpenUsageAccess = { PermissionGuide.open(this@MainActivity, GuideKind.USAGE, showCard = false) },
                            // The Accessibility route is the Play disclosure, so it is never opened straight from here
                            onTurnOnAccessibility = { stack.add(Route.Accessibility(firstRun = false)) },
                            onOpenEditor = { pkg, limitToSave, shared -> stack.add(Route.BlockEditor(pkg, limitToSave, shared)) },
                            onBack = ::pop,
                        )
                        Route.Scenes -> {
                            val picked by model.picked.collectAsStateWithLifecycle()
                            val packs by model.packs.collectAsStateWithLifecycle()
                            val packsLoaded by model.packsLoaded.collectAsStateWithLifecycle()
                            val packFrames by model.packFrames.collectAsStateWithLifecycle()
                            val labScenes by model.labScenes.collectAsStateWithLifecycle()
                            val labLoaded by model.labLoaded.collectAsStateWithLifecycle()
                            val limit by model.limit.collectAsStateWithLifecycle()
                            val marketCount by hiltViewModel<MarketDoorViewModel>().count.collectAsStateWithLifecycle()
                            // The carousel opens on the scene in use, so it waits until that and the lists it sits in are known
                            val pickedNow = picked
                            if (pickedNow == null || !packsLoaded || !labLoaded) {
                                Box(Modifier.fillMaxSize().background(RcTheme.colors.background))
                            } else SceneCarouselScreen(
                                scene = pickedNow.ref,
                                limit = limit ?: SettingsRepository.DEFAULT_LIMIT,
                                packs = packs,
                                packFrames = packFrames,
                                labScenes = labScenes,
                                preview = model::preview,
                                focus = scenesFocus?.let(SceneRef::decode),
                                onPickScene = model::useScene,
                                onOpenScene = {
                                    scenesFocus = it.encode()
                                    stack.add(Route.SceneDetail(it))
                                },
                                onMake = {
                                    scenesFocus = null
                                    stack.add(Route.Make())
                                },
                                onOpenJob = {
                                    scenesFocus = null
                                    stack.add(Route.Make())
                                },
                                onImport = { pickPack(leavesBuilder = false) },
                                onMarket = {
                                    scenesFocus = null
                                    marketVisit++
                                    stack.add(Route.Market)
                                },
                                marketCount = marketCount,
                                onBack = ::pop,
                            )
                        }
                        is Route.SceneDetail -> {
                            val scene by model.scene.collectAsStateWithLifecycle()
                            val picked by model.picked.collectAsStateWithLifecycle()
                            val packs by model.packs.collectAsStateWithLifecycle()
                            val packsLoaded by model.packsLoaded.collectAsStateWithLifecycle()
                            val packFrames by model.packFrames.collectAsStateWithLifecycle()
                            val labScenes by model.labScenes.collectAsStateWithLifecycle()
                            val labLoaded by model.labLoaded.collectAsStateWithLifecycle()
                            val alwaysOn by model.livingAlwaysOn.collectAsStateWithLifecycle()
                            val limit by model.limit.collectAsStateWithLifecycle()
                            // One lambda per scene edition: a remake that replaces the files builds the stage again,
                            // and a recomposition doesn't
                            val edition = picked?.edition
                            val preview = remember<suspend (SceneRef, Int) -> PreparedScene>(current.ref, edition) {
                                { ref, px -> model.preview(ref, px) }
                            }
                            SceneDetailScreen(
                                ref = current.ref,
                                limit = limit ?: SettingsRepository.DEFAULT_LIMIT,
                                inUse = scene == current.ref,
                                packs = packs,
                                packsLoaded = packsLoaded,
                                packFrames = packFrames,
                                labScenes = labScenes,
                                labLoaded = labLoaded,
                                livingAlwaysOn = alwaysOn,
                                onLivingAlwaysOn = model::setLivingAlwaysOn,
                                preview = preview,
                                onUse = { model.useScene(current.ref) },
                                onShare = ::share,
                                onSave = ::saveToPhone,
                                onFix = { stack.add(Route.Redo(it)) },
                                onDelete = model::deletePack,
                                onBack = ::pop,
                                onOpenListing = { stack.add(Route.MarketScene(it)) },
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
                            val homeCard by model.card.collectAsStateWithLifecycle()
                            val victimSize by model.victimSize.collectAsStateWithLifecycle()
                            // Nothing is built until the stored pick, today's count and the limit are known: only
                            // the Surface's background shows for that moment
                            val pick = picked
                            val reels = count
                            val dailyLimit = limit
                            val rows = perApp
                            if (pick != null && reels != null && dailyLimit != null && rows != null) {
                                val stopped = trackingOn.value && trackingStopped.value
                                val today = Today(reels, dailyLimit, sceneName(pick.ref, packs, packsLoaded, labScenes), trackingOn.value && !stopped, endingOf(pick.ref), stopped)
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
                                // The card's still of the scene in use, drawn ahead (it's what the pet lands as when it flies to Scenes)
                                LaunchedEffect(pick.ref, pick.edition) {
                                    delay(STILL_WARM_MS)
                                    scenesModel.still(pick.ref, 0, dailyLimit, cardPx)
                                }
                                NightHome(
                                    today = today,
                                    perApp = rows,
                                    untilMidnight = untilMidnight,
                                    prepare = prepare,
                                    onTurnOn = { stack.add(Route.Accessibility(false, stopped = stopped)) },
                                    onScenes = {
                                        petFlight.toScenes(pick.ref, homeStage, scenesModel.peekStill(pick.ref, cardPx), motionOn)
                                        stack.add(Route.Scenes)
                                    },
                                    stageMotion = homeStage,
                                    onMake = { stack.add(Route.Make()) },
                                    onStats = { stack.add(Route.Record) },
                                    onLimits = { stack.add(Route.Limits()) },
                                    onSettings = { stack.add(Route.Settings) },
                                    onSetLimit = model::setLimit,
                                    victimSize = victimSize,
                                    onSetVictimSize = model::setVictimSize,
                                    maxPetDp = stageMaxDp(pick.ref),
                                    onShareObituary = { shareObituary(pick.ref, today, rows) },
                                    sharing = obituaryBusy.value,
                                    greet = greet,
                                    onGreeted = {
                                        greet = false
                                        happyMoments.happened(HappyMoment.SURVIVED_DAY)
                                    },
                                    card = homeCard?.let { c ->
                                        {
                                            HomeCardView(
                                                c,
                                                onYes = {
                                                    model.answerCard(c, yes = true)
                                                    if (c == HomeCard.NOTES && Build.VERSION.SDK_INT >= 33) notesPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                                    if (c == HomeCard.KEEP) stack.add(Route.KeepRunning)
                                                },
                                                onNo = { model.answerCard(c, yes = false) },
                                            )
                                        }
                                    },
                                )
                            }
                        }
                        Route.Welcome -> WithPick { pick, name, limit, prepare ->
                            WelcomeScreen(name = name, limit = limit, prepare = prepare, onNext = { stack.add(Route.Pick) }, copy = welcomeCopy(pick.ref, limit))
                        }
                        Route.Pick -> WithPick { pick, _, limit, prepare ->
                            PickScreen(
                                picked = pick.ref,
                                limit = limit,
                                prepare = prepare,
                                onPick = { model.pickScene(it, SceneSource.ONBOARDING) },
                                onNext = { stack.add(Route.Accessibility(true)) },
                            )
                        }
                        is Route.Accessibility -> WithPick { _, name, _, prepare ->
                            // Leaving never depends on a grant. The first run ends onboarding before the stack changes,
                            // so neither a crash nor a restore can put the user back into it. One tap only.
                            var leaving by remember(current) { mutableStateOf(false) }
                            fun leave(openGuide: Boolean) {
                                if (leaving) return
                                leaving = true
                                // The guide opens first: a rotation while the write below runs ends this@MainActivity scope, and the
                                // guide would be lost (the restored stack is stripped to Home, since onboarding is done)
                                if (openGuide) PermissionGuide.open(this@MainActivity, if (current.stopped) GuideKind.RESTART else GuideKind.ACCESSIBILITY, showCard = false)
                                lifecycleScope.launch {
                                    if (current.firstRun) model.finishOnboarding()
                                    setStack(exitAccessibility(stack.toList(), current.firstRun))
                                }
                            }
                            AccessibilityScreen(
                                name = name,
                                prepare = prepare,
                                showBack = !current.firstRun,
                                onOpenSettings = { leave(openGuide = true) },
                                onNotNow = { leave(openGuide = false) },
                                // The first run goes back to Pick, or leaves the app if nothing is under it
                                onBack = { if (current.firstRun && stack.size <= 1) finish() else pop() },
                                stopped = current.stopped,
                            )
                        }
                    }
                    }
                    // Over every screen: the pet between Home and Scenes
                    PetFlightLayer(petFlight) { homeStage.shown }
                    // Only over the screens it was offered on: it isn't about the screen that comes next
                    val undo by model.undoablePick.collectAsStateWithLifecycle()
                    val undoNow = undo
                    val undoHere = top == Route.Scenes || top is Route.SceneDetail
                    if (undoNow != null && !undoHere) LaunchedEffect(undoNow) { model.dismissPickUndo() }
                    run {
                        val packs by model.packs.collectAsStateWithLifecycle()
                        val packsLoaded by model.packsLoaded.collectAsStateWithLifecycle()
                        val labScenes by model.labScenes.collectAsStateWithLifecycle()
                        PickUndoBar(
                            undoNow?.takeIf { undoHere },
                            undoNow?.let { sceneName(it.picked, packs, packsLoaded, labScenes) } ?: "",
                            model::undoPick,
                            model::dismissPickUndo,
                        )
                    }
                    // A pack opened from another app or picked in the builder is confirmed here, whatever screen is showing
                    val pending by model.pending.collectAsStateWithLifecycle()
                    val importProblem by model.importProblem.collectAsStateWithLifecycle()
                    ImportDialogs(
                        pending,
                        importProblem,
                        { add ->
                            model.confirmImport(add)
                            if (add && importLeavesBuilder) setStack(leaveBuilder(stack.toList()))
                            importLeavesBuilder = false
                        },
                        model::dismissImportProblem,
                        onPickAnother = { pickPack(importLeavesBuilder) },
                        onUpdate = { Updates.openStore(this@MainActivity) },
                    )
                    // What the shop did, wherever it was started or redeemed (a purchase finished at start too), in
                    // the pill: no dialog titled for one feature over whatever screen is open
                    val shopNote by model.shopMessage.collectAsStateWithLifecycle()
                    LaunchedEffect(shopNote) {
                        val note = shopNote ?: return@LaunchedEffect
                        pill.show(this@MainActivity.text(shopNoteText(note)))
                        model.dismissShopMessage()
                    }
                    // Last, so it sits over every screen
                    ProblemPillHost(pill, Modifier.fillMaxSize().wrapContentSize(Alignment.BottomCenter))
                }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        followIntent(intent)
    }

    // What an intent asks for. This activity is exported, so its extras are anyone's: a bundle that won't unparcel (a
    // class this app doesn't have) or a value of the wrong type reads as nothing asked, never a crash, which would take
    // the reel service's process down too. Each ask is read on its own, so one bad read doesn't drop the others.
    private fun followIntent(intent: Intent?) {
        val asks: List<(Intent?) -> Unit> = listOf(
            ::handleOpenedFile,
            ::openBuilderIfAsked,
            ::openLimitsIfAsked,
            ::openKeepRunningIfAsked,
            ::openAccessibilityIfAsked,
            ::openTalkIfAsked,
            ::openSceneIfAsked,
        )
        for (ask in asks) {
            try {
                ask(intent)
            } catch (e: RuntimeException) {
                Stats.error("intent extras unreadable", e)
            }
        }
    }

    // Images shared in (ShareInActivity) wait on the builder's Your AI tab; a finished scene's notification opens Our AI
    private fun openBuilderIfAsked(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_BUILDER, false) == true) requestedRoute.value = Route.Make(yourAi = intent.getBooleanExtra(EXTRA_YOUR_AI, false))
    }

    // The tracking notice's "Keep it running"
    private fun openKeepRunningIfAsked(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_KEEP_RUNNING, false) == true) requestedRoute.value = Route.KeepRunning
    }

    // The "Android stopped it" notice: the disclosure first, then Android's switch, never straight to the switch
    private fun openAccessibilityIfAsked(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_ACCESSIBILITY, false) == true) requestedRoute.value = Route.Accessibility(false, stopped = true)
    }

    // A reply's notification
    private fun openTalkIfAsked(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_TALK, false) == true) requestedRoute.value = Route.Talk
    }

    // The block screen's "Change the limit" opens that app's limit
    private fun openLimitsIfAsked(intent: Intent?) {
        intent?.getStringExtra(BlockActivity.EXTRA_OPEN_LIMITS)?.let { requestedRoute.value = Route.Limits(it) }
    }

    // A market notice opens its scene's page, or the Scenes screen when the phone doesn't know the scene. An id that
    // isn't installed is never routed to.
    private fun openSceneIfAsked(intent: Intent?) {
        intent?.getStringExtra(EXTRA_OPEN_SCENE)?.let { id ->
            lifecycleScope.launch { requestedRoute.value = if (model.isInstalled(id)) Route.SceneDetail(SceneRef.Installed(id)) else Route.Scenes }
        }
        if (intent?.getBooleanExtra(EXTRA_OPEN_SCENES, false) == true) requestedRoute.value = Route.Scenes
    }

    // Leaving the app: a new scene or limit picked here shows on the home screen widget
    override fun onStop() {
        super.onStop()
        PetWidgets.refresh(this)
    }

    private fun refreshWatch() {
        trackingOn.value = PermissionUtils.isReelServiceEnabled(this)
        if (!trackingOn.value || PermissionUtils.isReelServiceRunning(this)) trackingStopped.value = false
        // "Watching your reels" only while the service runs: Android keeps a stopped one listed as on
        watchCheck?.cancel()
        watchCheck = lifecycleScope.launch {
            val age = SystemClock.uptimeMillis() - Process.getStartUptimeMillis()
            val watch = settleWatch({ PermissionUtils.watch(this@MainActivity) }) { delay(bindGraceMs(age)) }
            trackingOn.value = watch != Watch.OFF
            trackingStopped.value = watch == Watch.STOPPED
        }
    }

    // Android can turn the service off (updates, force stops), so this is checked on every return
    override fun onResume() {
        super.onResume()
        // Back from Settings, by the guide or by hand: the floating guide has done its job
        PermissionGuide.dismiss()
        refreshWatch()
        usageOn.value = PermissionUtils.hasUsageStatsPermission(this)
        model.resumed()
        resumes.intValue++
        // The server's config (spaced to every few hours), then an update the server asked for
        lifecycleScope.launch {
            remote.refresh()
            launch { feedback.checkReplies() }
            updates.resumeIfStarted()
            updates.nudgeIfDue(remote.app.value)
        }
    }

    // What the onboarding screens share: the picked scene, its name, the limit, and its stage. prepare is built from
    // the same pick in the same composition, so a new pick and its stage arrive together. Nothing shows until the
    // stored pick and limit are known.
    @Composable
    private fun WithPick(content: @Composable (pick: PickedScene, name: String, limit: Int, prepare: suspend (Int) -> PreparedScene?) -> Unit) {
        val picked by model.picked.collectAsStateWithLifecycle()
        val limit by model.limit.collectAsStateWithLifecycle()
        val packs by model.packs.collectAsStateWithLifecycle()
        val packsLoaded by model.packsLoaded.collectAsStateWithLifecycle()
        val labScenes by model.labScenes.collectAsStateWithLifecycle()
        val pick = picked ?: return
        val dailyLimit = limit ?: return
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
        content(pick, sceneName(pick.ref, packs, packsLoaded, labScenes), dailyLimit, prepare)
    }

    // A .doompet opened from another app (files, chat apps) lands here. Only content the sender shares
    // is read: no file:// paths (they could point into this app's own storage) and not this app's own
    // FileProvider.
    private fun handleOpenedFile(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val uri = intent.data ?: return
        if (!isSharedByAnotherApp(uri.scheme, uri.authority, packageName)) return
        importLeavesBuilder = false
        model.importPack(uri)
    }

    private fun shareObituary(ref: SceneRef, today: Today, perApp: List<AppCount>) {
        if (obituaryBusy.value) return
        obituaryBusy.value = true
        lifecycleScope.launch {
            try {
                val date = LocalDate.now()
                val card = obituaryCard(today, perApp, date) ?: return@launch
                val uri = obituaryExporter.export(ref, card, date)
                Stats.log(StatEvent.Shared(Shareable.OBITUARY))
                // Our own image inbox takes pictures for the scene builder; offering it for the obituary is noise
                val chooser = Intent.createChooser(obituaryShareIntent(uri), obituaryShareTitle(today.ending))
                    .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(this@MainActivity, ShareInActivity::class.java)))
                startActivity(chooser)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                pill.show(obituaryFailed(today.ending))
            } finally {
                obituaryBusy.value = false
            }
        }
    }

    private fun share(localId: String) {
        lifecycleScope.launch {
            val uri = model.exportPack(localId)
            Stats.log(StatEvent.Shared(Shareable.SCENE))
            val send = Intent(Intent.ACTION_SEND)
                .setType(PACK_MIME)
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(send, str(R.string.main_activity_share_scene)))
        }
    }

    companion object {
        const val EXTRA_OPEN_BUILDER = "dev.vishnuv.realitycheck.OPEN_BUILDER"
        const val EXTRA_YOUR_AI = "dev.vishnuv.realitycheck.YOUR_AI"
        const val EXTRA_OPEN_SCENE = "dev.vishnuv.realitycheck.OPEN_SCENE"
        const val EXTRA_OPEN_SCENES = "dev.vishnuv.realitycheck.OPEN_SCENES"
        const val EXTRA_OPEN_KEEP_RUNNING = "dev.vishnuv.realitycheck.OPEN_KEEP_RUNNING"
        const val EXTRA_OPEN_TALK = "dev.vishnuv.realitycheck.OPEN_TALK"
        const val EXTRA_OPEN_ACCESSIBILITY = "dev.vishnuv.realitycheck.OPEN_ACCESSIBILITY"
        // Our own type: a chat app passes it on, and a phone with DoomPet opens the file here with no chooser
        private const val PACK_MIME = "application/vnd.doompet"
        private const val SAVING_PACK = "saving_pack"
        private const val IMPORT_LEAVES_BUILDER = "import_leaves_builder"
    }
}

private const val MIDNIGHT_TICK_MS = 60_000L
// How a screen fades in over the last one (it waits a little, so the old one is mostly gone), and how the old one goes
private const val SCREEN_IN_MS = 260
private const val SCREEN_IN_DELAY_MS = 80
private const val SCREEN_OUT_MS = 200
// Home waits this long before drawing the Scenes card's still, so the stage starts first
private const val STILL_WARM_MS = 1_500L
// How long a shared pack's provider gets to hand over the file
private const val IMPORT_TIMEOUT_MS = 60_000L

// Whether a fresh onCreate follows its intent's asks: not after a rotation or process death (restored), and not when
// Recents started it again with the intent it was first opened with (a notice, a share, a file)
internal fun followsStartIntent(restored: Boolean, flags: Int): Boolean =
    !restored && flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0
// A happy moment's screen change and animation finish before Play's review sheet comes up
private const val REVIEW_SETTLE_MS = 1_200L

// A scene's name as a file name
internal fun safePackName(name: String): String = name.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().ifEmpty { "scene" }

// Android lets DoomPet use the battery without restrictions ("Unrestricted", "Don't optimize")
private fun batteryUnrestricted(context: android.content.Context): Boolean =
    context.getSystemService(android.os.PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true
