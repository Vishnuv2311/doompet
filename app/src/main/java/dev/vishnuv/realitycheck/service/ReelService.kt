package dev.vishnuv.realitycheck.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.KeyguardManager
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import dagger.hilt.android.AndroidEntryPoint
import dev.vishnuv.realitycheck.BuildConfig
import dev.vishnuv.realitycheck.ads.MetaEvents
import dev.vishnuv.realitycheck.cloud.marketLinks
import dev.vishnuv.realitycheck.stats.StatEvent
import dev.vishnuv.realitycheck.stats.Stats
import dev.vishnuv.realitycheck.data.AppLimitDao
import dev.vishnuv.realitycheck.data.ReelDayDao
import dev.vishnuv.realitycheck.data.SettingsRepository
import dev.vishnuv.realitycheck.data.WatchDay
import dev.vishnuv.realitycheck.data.WatchDayDao
import dev.vishnuv.realitycheck.data.WatchGuard
import dev.vishnuv.realitycheck.health.DetectHealth
import dev.vishnuv.realitycheck.notes.PetLook
import dev.vishnuv.realitycheck.notes.PetNotes
import dev.vishnuv.realitycheck.notes.headsUpFor
import dev.vishnuv.realitycheck.notes.headsUpNote
import dev.vishnuv.realitycheck.widget.PetWidgets
import dev.vishnuv.realitycheck.remote.RemoteConfigs
import dev.vishnuv.realitycheck.limits.LimitGrace
import dev.vishnuv.realitycheck.limits.UsageToday
import dev.vishnuv.realitycheck.limits.exemptPackages
import dev.vishnuv.realitycheck.overlay.PreparedScene
import dev.vishnuv.realitycheck.overlay.SceneOverlay
import dev.vishnuv.realitycheck.overlay.Scenes
import dev.vishnuv.realitycheck.overlay.VictimOverlay
import dev.vishnuv.realitycheck.overlay.WindowHost
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.scene.VictimSize
import dev.vishnuv.realitycheck.scene.VictimSpot
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.reel.Box
import dev.vishnuv.realitycheck.reel.Detectors
import dev.vishnuv.realitycheck.reel.PageVisits
import dev.vishnuv.realitycheck.reel.ReadPacer
import dev.vishnuv.realitycheck.reel.ReelCounter
import dev.vishnuv.realitycheck.reel.ReelNode
import dev.vishnuv.realitycheck.reel.UiEvent
import dev.vishnuv.realitycheck.scene.MotionPolicy
import dev.vishnuv.realitycheck.scene.PowerState
import dev.vishnuv.realitycheck.ui.MainActivity
import dev.vishnuv.realitycheck.ui.home.endingOf
import dev.vishnuv.realitycheck.ui.limits.BlockActivity
import dev.vishnuv.realitycheck.util.PermissionUtils
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Counts reels and drives the scene overlay.
// Battery: until a reel app is in front the service only hears window changes (app switches). With a reel
// app in front it also hears scrolls and content changes, and ReadPacer decides when the tree is read.
// Tree reads run on their own thread, the overlay on the main thread.
@AndroidEntryPoint
class ReelService : AccessibilityService() {
    @Inject lateinit var reelDays: ReelDayDao
    @Inject lateinit var watchDays: WatchDayDao
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var packs: PackStore
    @Inject lateinit var appLimits: AppLimitDao
    @Inject lateinit var usage: UsageToday
    @Inject lateinit var grace: LimitGrace
    @Inject lateinit var remote: RemoteConfigs

    // App limits. A failed check is logged and dropped, never a crash of the service.
    private val limitScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main + CoroutineExceptionHandler { _, e -> Stats.error("limit check failed", e) },
    )
    private lateinit var limitWatch: LimitWatch
    private val closingNotice by lazy { ClosingNotice(this) } // main thread only

    private val main = Handler(Looper.getMainLooper())
    private val readerThread = HandlerThread("reel-reader").apply { start() }
    private val reader = Handler(readerThread.looper)
    // Counting, scene builds and saves. A failure is logged and dropped: uncaught, it would kill the process, and
    // the next reel would kill it again
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, e -> Stats.error("reel service work failed", e) },
    )
    private val pacer = ReadPacer()
    private val counter = ReelCounter() // reader thread only
    private val pages = PageVisits() // reader thread only
    private val health by lazy { DetectHealth(applicationContext) } // reader thread
    @Volatile private var limitLoggedDay = ""
    private val watchGuard = WatchGuard() // shouldWrite on the main thread, forget on IO
    private val motion = MotionPolicy()
    private var overlay: VictimOverlay? = null // main thread only
    private var foreground: String? = null
    // The overlay's count for this stay in the app in front: one that runs past midnight keeps counting up
    @Volatile private var stay = StayCount(LocalDate.now().toString())
    // The reel app in front is showing its reel viewer (not its home feed, a long video or the camera):
    // the overlay shows only then. Main thread only; set by reads.
    private var reelScreen = false
    // A panel (the comments) lies over the reel: the overlay hides until it goes. Main thread only; set by reads.
    private var covered = false
    private var listening = false
    private var listeningContent = false
    private val readNow = Runnable { reader.post(::read) }
    private var screenSize = 0 to 0 // main thread only

    // Debug builds only: tree dumps for the detector tests (DebugDump)
    private var debugDump: DebugDump? = null

    override fun onServiceConnected() {
        // First, so the widget and Home built below already read it as running
        ServiceLink.onConnected()
        dev.vishnuv.realitycheck.ui.onboarding.guide.PermissionGuide.onAccessibilityConnected(this)
        if (BuildConfig.DEBUG) debugDump = DebugDump(this, reader, { rootInActiveWindow }, ::allWindowRoots).also { it.start() }
        listenForReels(false)
        markWatching()
        // Once per install: for install ads (a no-op until the Meta app id is set) and our own statistics
        scope.launch(Dispatchers.IO) {
            MetaEvents.trackingOn(this@ReelService)
            Stats.trackingOn(this@ReelService)
        }
        screenSize = currentScreenSize()
        // View ids and labels from config/detectors, when the server has changed them (RemoteConfigs)
        scope.launch { remote.detectors.collect(Detectors::use) }
        // The overlay is rebuilt whenever another scene is picked, its files or frames shown change,
        // always-on motion is switched, or the victim changes size. A move doesn't rebuild it.
        scope.launch {
            combine(settings.picked, settings.livingAlwaysOn, settings.victimSize, ::Triple).distinctUntilChanged().collect { (picked, alwaysOn, size) ->
                // A failed build keeps the collector, so the next pick still rebuilds the overlay
                try {
                    val (ref, framesShown) = picked
                    // Decoding a pack's images reads files: off the main thread
                    val dp = VictimSize.dp(size)
                    val px = (dp * resources.displayMetrics.density).toInt()
                    val prepared = Scenes.prepare(this@ReelService, ref, px, packs, framesShown)
                    // What a crash in the overlay was playing, and which victim people use: a built-in's name, a market
                    // listing's id, or only "pack"
                    val listing = (ref as? SceneRef.Installed)?.let { marketLinks(this@ReelService).listingFor(it.localId) }
                    Stats.sceneInUse(ref, listing)
                    val spot = settings.victimSpot.first()
                    withContext(Dispatchers.Main) { useScene(prepared, px, alwaysOn, spot) }
                    // The home screen widget shows the same scene
                    PetWidgets.refresh(this@ReelService)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Stats.error("scene not built", e)
                }
            }
        }
        limitWatch = LimitWatch(
            limitScope,
            appLimits.all().map { rows -> rows.associate { it.packageName to it.minutes } },
            usedToday = { pkg ->
                try {
                    withContext(Dispatchers.IO) {
                        // Access taken away mid-read reads as 0 used, not null: ask again after
                        usage.used(pkg, System.currentTimeMillis())?.takeIf { PermissionUtils.hasUsageStatsPermission(this@ReelService) }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Stats.error("usage read failed", e)
                    null // unknown: never block on it
                }
            },
            // A PackageManager query, but it runs only for a limited app, at entry and when its timer
            // fires, so a new default dialer or launcher is never blocked
            exempt = { it == LOCK_SCREEN || it in exemptPackages(this) },
            graceLeftMs = grace::leftMs,
            warn = ::warnClosing,
            block = ::closeApp,
        )
        // Rebound while a reel app is already in front: no window change may come, so look now
        main.removeCallbacks(checkFront)
        main.postDelayed(checkFront, FRONT_SETTLE_MS)
    }

    // One minute before an "Open anyway" ends. Runs on limitScope (the main thread), only while the app is in front.
    // Not a Toast: Android drops a background app's toasts while its notifications are off (ClosingNotice).
    private fun warnClosing(pkg: String) {
        val label = try {
            packageManager.getApplicationInfo(pkg, 0).loadLabel(packageManager).toString()
        } catch (e: Exception) {
            pkg
        }
        closingNotice.show("$label closes in 1 minute")
    }

    // The last look before closing an app: it must still be the active window (System UI or the keyboard
    // over it counts), so a lagging front app never closes something else, an exempt app least of all.
    // An unknown active window closes nothing: the next entry into the app checks again.
    // The active window is asked for on the reader thread (see checkFront), the block screen opened on main.
    private fun closeApp(pkg: String, usedMs: Long, limitMinutes: Int) {
        if (getSystemService(KeyguardManager::class.java).isKeyguardLocked) return
        reader.post {
            val active = activePackage() ?: return@post
            if (active != pkg && active !in PASS_THROUGH && active != keyboard()) return@post
            main.post {
                // Left while the reader looked: leaving isn't a reason to block
                if (foreground != pkg) return@post
                try {
                    startActivity(BlockActivity.intent(this, pkg, usedMs, limitMinutes))
                } catch (e: RuntimeException) {
                    Stats.error("couldn't open the block screen", e)
                }
            }
        }
    }

    // A rotation or unfold while a reel app is in front: the windows go back on for the new screen. Anything else
    // that changes the configuration costs this one compare.
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val size = currentScreenSize()
        if (size == screenSize) return
        screenSize = size
        val pkg = foreground ?: return
        if (Detectors.forPackage(pkg) == null) return
        overlay?.hide()
        showOverlay(pkg)
    }

    private fun currentScreenSize() = resources.displayMetrics.let { it.widthPixels to it.heightPixels }

    private fun useScene(scene: PreparedScene, px: Int, alwaysOn: Boolean, spot: VictimSpot) {
        // Also the first build after connecting: a read may already have found the reel viewer
        val showing = reelScreen
        overlay?.release()
        val host = WindowHost(this)
        overlay = VictimOverlay(
            this,
            host,
            scene.player(this, host, px, motion = { motion.motion(powerState(), SystemClock.elapsedRealtime()) }, alwaysOn),
            px,
            spot,
            onMoved = { scope.launch { settings.setVictimSpot(it) } },
            onResize = { scope.launch { settings.toggleVictimBig() } },
            onOpen = ::openDoomPet,
        )
        if (showing) showOverlay(foreground ?: return)
    }

    // Long press on the victim: a new task, so it lands on home. The launcher's intent, built here rather than
    // asked of PackageManager on the touch path.
    private fun openDoomPet() {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setClass(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        try {
            startActivity(intent)
        } catch (e: RuntimeException) {
            Stats.error("couldn't open DoomPet", e)
        }
    }

    private fun showOverlay(pkg: String) {
        scope.launch {
            val (count, limit) = today()
            val shown = stayCount(count)
            withContext(Dispatchers.Main) { if (foreground == pkg && reelScreen) overlay?.show(shown, limit) }
        }
    }

    // A read found the reel viewer on screen and uncovered, or not
    private fun onReelScreen(pkg: String, on: Boolean, panel: Boolean) {
        if (pkg != foreground) return
        if (panel != covered) {
            covered = panel
            // Closing a panel may send no scroll or tap (a back gesture), so while one is up content changes read too,
            // paced like any other; once it's gone the app goes back to what it listens for
            listenForReels(true, content = pkg in Detectors.contentDriven || panel)
        }
        if (on == reelScreen) return
        reelScreen = on
        if (on) showOverlay(pkg) else overlay?.hide()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (BuildConfig.DEBUG) countEvent(event)
        val pkg = event.packageName?.toString() ?: return
        // An event's package isn't the app in front: keyboards, toasts, popups and the launcher's
        // animations send window changes too. Once window changes settle, ask whose window is active.
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            main.removeCallbacks(checkFront)
            main.postDelayed(checkFront, FRONT_SETTLE_MS)
        }
        if (pkg != foreground || Detectors.forPackage(pkg) == null) return
        // Taps and window changes inside the app can open or leave its reel viewer: read once they settle
        paceRead(
            when (event.eventType) {
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> UiEvent.CONTENT
                else -> UiEvent.SWIPE
            },
        )
    }

    // A read that landed mid-swipe (two pages on screen) is followed by one more once the pager has snapped, so a reel
    // flicked to just before a read isn't lost. One per swipe: a finger held still mid-drag sends no events and
    // mustn't start a loop of reads. Main thread only.
    private var settleReadLeft = false

    private fun readAgainAfterSwipe() {
        if (!settleReadLeft || pacer.due != null) return
        settleReadLeft = false
        main.removeCallbacks(readNow)
        main.postDelayed(readNow, SETTLE_READ_MS)
    }

    private fun paceRead(kind: UiEvent) {
        if (kind == UiEvent.SWIPE) settleReadLeft = true
        // Pacer times are uptime-based, like Handler.postAtTime
        val previous = pacer.due
        val due = pacer.onEvent(kind, SystemClock.uptimeMillis()) ?: return
        if (due == previous) return
        main.removeCallbacks(readNow)
        main.postAtTime(readNow, due)
    }

    // Debug builds log how many events arrive per type and source class, every 10 s
    private val eventCounts = HashMap<String, Int>()
    private var countsSince = 0L

    private fun countEvent(event: AccessibilityEvent) {
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            val age = SystemClock.uptimeMillis() - event.eventTime
            Log.d(TAG, "scroll: from=${event.fromIndex} to=${event.toIndex} of ${event.itemCount} y=${event.scrollY} age=$age")
        }
        val key = "${AccessibilityEvent.eventTypeToString(event.eventType)} ${event.className}"
        eventCounts[key] = (eventCounts[key] ?: 0) + 1
        val now = SystemClock.uptimeMillis()
        if (now - countsSince < 10_000) return
        if (countsSince != 0L) Log.d(TAG, "events in 10 s: $eventCounts")
        eventCounts.clear()
        countsSince = now
    }

    // Main thread. The active window is asked for on the reader thread: rootInActiveWindow waits for the front
    // app's UI thread, which may be busy, and on main that wait would stall the overlay and its long press.
    private val checkFront = Runnable {
        // The lock screen is System UI too, but it leaves the reel app: accessibility overlays draw over it
        if (getSystemService(KeyguardManager::class.java).isKeyguardLocked) return@Runnable onAppInFront(LOCK_SCREEN)
        reader.removeCallbacks(lookUpFront)
        reader.post(lookUpFront)
    }

    // Reader thread; answers arrive on main in the order they were asked
    private val lookUpFront = Runnable {
        val pkg = activePackage() ?: return@Runnable
        if (pkg !in PASS_THROUGH && pkg != keyboard()) main.post { onAppInFront(pkg) }
    }

    // Reader thread only
    private fun activePackage(): String? = rootInActiveWindow?.packageName?.toString()

    // Debug dumps only (reader thread): every window's root. Windows are asked for just for the dump, then the flag
    // goes back, so the service never pays for window tracking.
    private fun allWindowRoots(): List<AccessibilityNodeInfo> {
        val info = serviceInfo ?: return emptyList()
        val before = info.flags
        serviceInfo = info.apply { flags = before or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS }
        return try {
            Thread.sleep(300)
            windows.mapNotNull { it.root }
        } finally {
            serviceInfo?.let { serviceInfo = it.apply { flags = before } }
        }
    }

    private fun onAppInFront(pkg: String) {
        if (BuildConfig.DEBUG) Log.d(TAG, "in front: $pkg")
        markWatching()
        if (pkg == foreground) return
        foreground = pkg
        stay = StayCount(LocalDate.now().toString())
        limitWatch.onFront(pkg)
        val reelApp = Detectors.forPackage(pkg) != null
        listenForReels(reelApp, content = pkg in Detectors.contentDriven)
        pacer.cancel()
        main.removeCallbacks(readNow)
        reelScreen = false
        covered = false
        overlay?.hide()
        // The overlay comes back once a read finds the reel viewer
        if (reelApp) paceRead(UiEvent.SWIPE)
    }

    // Notes that the service was on today, so a day with no reels can be told from a day nobody watched.
    // Once a day: after the first call each one is a date lookup and a compare, with no write.
    private fun markWatching() {
        val day = LocalDate.now()
        if (!watchGuard.shouldWrite(day.toEpochDay())) return
        scope.launch(Dispatchers.IO) {
            try {
                watchDays.mark(WatchDay(day.toString()))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                watchGuard.forget()
                Stats.error("watch day not saved", e)
            }
        }
    }

    // Reader thread, where an uncaught throw (a node gone stale, a detector bug) would kill the process
    private fun read() {
        try {
            readTree()
        } catch (e: Exception) {
            Stats.error("reel read failed", e)
        }
    }

    private fun readTree() {
        val now = SystemClock.uptimeMillis()
        main.post { pacer.onRead(now) }
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: return
        val detector = Detectors.forPackage(pkg) ?: return
        if (BuildConfig.DEBUG) debugDump?.sawRead(root)
        val seen = detector.read(AndroidNode(root), screen())
        main.post { onReelScreen(pkg, seen != null && !seen.covered, seen?.covered == true) }
        val fingerprint = seen?.page?.let { pages.fingerprint(pkg, it, System.currentTimeMillis()) } ?: seen?.fingerprint
        val day = LocalDate.now().toString()
        health.onRead(day, pkg, viewer = seen != null, toldApart = fingerprint != null)
        if (fingerprint == null) {
            if (seen?.swiping == true) main.post(::readAgainAfterSwipe)
            if (BuildConfig.DEBUG) Log.d(TAG, if (seen == null) "read: $pkg isn't on its reel viewer" else if (seen.swiping) "read: mid-swipe in $pkg" else if (seen.covered) "read: a panel covers the reel in $pkg" else "read: no reel told apart in $pkg")
            return
        }
        if (!counter.accept(LocalDate.now(), pkg, fingerprint)) {
            if (BuildConfig.DEBUG) Log.d(TAG, "read: already counted in $pkg")
            return
        }
        // Never log the fingerprint: it holds the reel's caption
        if (BuildConfig.DEBUG) Log.d(TAG, "counted a reel in $pkg")
        health.onCounted(day, pkg)
        scope.launch {
            // A full disk fails the save: this reel goes uncounted, the next one is tried again
            try {
                reelDays.increment(day, pkg)
                val (count, limit) = today()
                // The reel that reaches the limit; a restart past it logs nothing more
                if (count == limit && limitLoggedDay != day) {
                    limitLoggedDay = day
                    Stats.log(StatEvent.LimitReached)
                }
                PetWidgets.onCount(this@ReelService, count, limit)
                headsUp(day, count, limit)
                val shown = stayCount(count, day)
                val power = powerState()
                withContext(Dispatchers.Main) {
                    overlay?.hit(shown, limit, motion.motion(power, SystemClock.elapsedRealtime()))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Stats.error("counted reel not handled", e)
            }
        }
    }

    // 10 reels left, and the last reel (notes/NoteCopy): each on one exact count, and once a day here too, so a
    // service restart or a limit change can't send one twice. The picture is decoded only for these two notes.
    private val headsUpSent = HashMap<String, String>() // kind -> day; the counting coroutine only

    private suspend fun headsUp(day: String, count: Int, limit: Int) {
        val kind = headsUpFor(count, limit) ?: return
        synchronized(headsUpSent) {
            if (headsUpSent[kind.name] == day) return
            headsUpSent[kind.name] = day
        }
        if (!PetNotes.allowed(this)) return
        val picked = settings.picked.first()
        val name = withContext(Dispatchers.IO) { PetLook.name(picked.ref, packs) }
        val size = (NOTE_PICTURE_DP * resources.displayMetrics.density).toInt()
        val picture = withContext(Dispatchers.IO) { PetLook.still(this@ReelService, picked.ref, packs, picked.framesShown, count, limit, size) }
        PetNotes.headsUp(this, headsUpNote(kind, name, count, limit, endingOf(picked.ref)), picture)
    }

    // Today's count as this stay's overlay shows it; everything else (the widget, notes, Home) uses today's own
    private suspend fun stayCount(todayCount: Int, day: String = LocalDate.now().toString()): Int =
        stay.shown(day, todayCount) { earlier -> reelDays.totalNow(earlier) }

    private suspend fun today(): Pair<Int, Int> =
        reelDays.totalNow(LocalDate.now().toString()) to settings.dailyLimit.first()

    // Read on a hit only: no receivers or polling for screen, battery saver or temperature
    private fun powerState(): PowerState {
        val power = getSystemService(PowerManager::class.java)
        val thermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) power.currentThermalStatus else 0
        return PowerState(screenOn = power.isInteractive, powerSave = power.isPowerSaveMode, thermal = thermal)
    }

    private fun listenForReels(on: Boolean, content: Boolean = false) {
        // Null once the connection is gone (a late answer at teardown)
        val info = serviceInfo ?: return
        if (on == listening && content == listeningContent && info.eventTypes != 0) return
        listening = on
        listeningContent = content
        serviceInfo = info.apply {
            // Content changes cover versions that replace a video's accessible content without a
            // scroll event. Subscribe only for affected foreground apps; ReadPacer bounds tree reads.
            // Taps catch entering/leaving the viewer. Keep notificationTimeout at zero so actual
            // swipes aren't lost to a stream of content updates.
            eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                (if (on) AccessibilityEvent.TYPE_VIEW_SCROLLED or AccessibilityEvent.TYPE_VIEW_CLICKED else 0) or
                if (on && content) AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED else 0
            flags = flags or AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
        }
    }

    // The keyboard opens over a reel app (comments) without the user leaving it
    private fun keyboard(): String? =
        Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)?.substringBefore('/')

    private fun screen(): Box {
        val metrics = resources.displayMetrics
        return Box(0, 0, metrics.widthPixels, metrics.heightPixels)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        ServiceLink.onDisconnected()
        main.removeCallbacksAndMessages(null)
        debugDump?.stop()
        closingNotice.dismiss()
        overlay?.release()
        // Android's binder wrapper can keep a destroyed service reachable for a while; it shouldn't keep the scene too
        overlay = null
        if (::limitWatch.isInitialized) limitWatch.release()
        limitScope.cancel()
        scope.cancel()
        readerThread.quitSafely()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "ReelService"
        const val FRONT_SETTLE_MS = 150L

        // After a mid-swipe read: Instagram's snap measured about 300 ms on the Pixel 8 (2026-11-12)
        const val SETTLE_READ_MS = 300L
        const val NOTE_PICTURE_DP = 64
        // Windows that open over a reel app without the user leaving it. Our own overlays are never the
        // active window (not focusable), so DoomPet's screens count as leaving the reel app.
        val PASS_THROUGH = setOf("com.android.systemui")
        // Stands in for the app in front while the phone is locked; no reel app has this name
        const val LOCK_SCREEN = "lock screen"
    }
}

private class AndroidNode(private val info: AccessibilityNodeInfo) : ReelNode {
    override val viewId: String? get() = info.viewIdResourceName
    override val text: String? get() = info.text?.toString()
    override val description: String? get() = info.contentDescription?.toString()
    override val className: String? get() = info.className?.toString()
    override val clickable: Boolean get() = info.isClickable
    override val longClickable: Boolean get() = info.isLongClickable
    override val scrollable: Boolean get() = info.isScrollable
    override val bounds: Box by lazy { Rect().also(info::getBoundsInScreen).let { Box(it.left, it.top, it.right, it.bottom) } }
    override val childCount: Int get() = info.childCount
    override fun child(index: Int): ReelNode? = info.getChild(index)?.let(::AndroidNode)
    override val parent: ReelNode? get() = info.parent?.let(::AndroidNode)
    // AccessibilityNodeInfo equals another read of the same view in the same window
    override val key: Any get() = info
    override fun findByViewId(id: String): List<ReelNode> = info.findAccessibilityNodeInfosByViewId(id).map(::AndroidNode)
}
