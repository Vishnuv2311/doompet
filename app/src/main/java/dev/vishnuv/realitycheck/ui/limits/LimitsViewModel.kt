package dev.vishnuv.realitycheck.ui.limits

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.blockscreen.Background
import dev.vishnuv.realitycheck.blockscreen.BlockDesign
import dev.vishnuv.realitycheck.blockscreen.BlockScreens
import dev.vishnuv.realitycheck.blockscreen.Owner
import dev.vishnuv.realitycheck.blockscreen.PALETTE
import dev.vishnuv.realitycheck.blockscreen.Shown
import dev.vishnuv.realitycheck.data.AppLimit
import dev.vishnuv.realitycheck.data.AppLimitDao
import dev.vishnuv.realitycheck.data.ReelDayDao
import dev.vishnuv.realitycheck.data.SettingsRepository
import dev.vishnuv.realitycheck.limits.InstalledApps
import dev.vishnuv.realitycheck.limits.UsageSource
import dev.vishnuv.realitycheck.limits.UsageToday
import dev.vishnuv.realitycheck.limits.exemptPackages
import dev.vishnuv.realitycheck.overlay.SceneChoice
import dev.vishnuv.realitycheck.overlay.SceneStill
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.ui.blockscreen.PREVIEW_PET_DP
import dev.vishnuv.realitycheck.ui.blockscreen.PREVIEW_SCALE
import dev.vishnuv.realitycheck.ui.blockscreen.PREVIEW_SCREEN_H_DP
import java.io.File
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import dev.vishnuv.realitycheck.stats.StatEvent
import dev.vishnuv.realitycheck.stats.Stats

data class LimitsState(val rows: List<AppRow>, val usageGranted: Boolean)

/**
 * What one app's limit sheet shows under Block screen. [shown] is what its block screen shows; [sharedExists] tells an
 * app with its own design whether removing it brings back the shared design or the pet. [design] is the one shown
 * (own, else shared) and [photo] its background, decoded at the preview's size. The pet's [petName] is in the copy of
 * every state; [petStill] (today's stage, still) is drawn only when the pet shows.
 */
data class BlockPreview(
    val packageName: String,
    val shown: Shown,
    val sharedExists: Boolean,
    val design: BlockDesign?,
    val photo: ImageBitmap?,
    val petName: String,
    val petStill: ImageBitmap?,
    val count: Int,
    val limit: Int,
) {
    val dead: Boolean get() = count >= limit.coerceAtLeast(1)
}

/**
 * The sheet's design choices, apart from Android so tests drive them. Removing a limit also deletes the app's own
 * design. "Use the pet" deletes what the app shows: its own design (so the shared one or the pet comes back, which is
 * also "Use the shared design"), or the shared design, for every limited app without its own.
 */
internal class LimitDesigns(
    private val store: BlockScreens,
    private val limits: AppLimitDao,
    private val io: CoroutineDispatcher,
) {
    suspend fun removeLimit(packageName: String) {
        limits.remove(packageName)
        withContext(io) { store.remove(Owner.App(packageName)) }
    }

    suspend fun useThePet(packageName: String) = withContext(io) {
        when (store.shown(packageName)) {
            Shown.OWN -> store.remove(Owner.App(packageName))
            Shown.SHARED -> store.remove(Owner.Shared)
            Shown.PET -> Unit
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LimitsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: AppLimitDao,
    private val installedApps: InstalledApps,
    private val usageToday: UsageToday,
    private val usageSource: UsageSource,
    private val screens: BlockScreens,
    private val reelDays: ReelDayDao,
    private val settings: SettingsRepository,
    private val packs: PackStore,
) : ViewModel() {

    private val designs = LimitDesigns(screens, dao, Dispatchers.IO)

    private val iconCache = ConcurrentHashMap<String, ImageBitmap>()
    private val resumes = MutableStateFlow(0)

    // Null while the first load runs. A new limit list or a resume loads again; the newest load wins.
    val state: StateFlow<LimitsState?> = combine(dao.all(), resumes) { limits, _ -> limits }
        .mapLatest { limits -> withContext(Dispatchers.IO) { loadSafely(limits) } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun icon(packageName: String): ImageBitmap? = iconCache[packageName]

    // This view model lives with the activity, so it outlasts the screen: a screen that was left (not rotated)
    // marks what it holds as old, and the next one to open loads again.
    private var stale = true

    fun markStale() {
        stale = true
    }

    /** The first resume of a screen: loads again only if the last screen was left for good. */
    fun refreshIfStale() {
        if (!stale) return
        stale = false
        refresh()
    }

    // Called on every resume: access may have changed in Settings, and apps may have come or gone.
    fun refresh() {
        // The first load is already under way and reads the same things.
        if (state.value != null) resumes.value++
    }

    fun setLimit(packageName: String, minutes: Int) {
        viewModelScope.launch {
            dao.set(AppLimit(packageName, minutes))
            Stats.log(StatEvent.AppLimitSet(minutes))
        }
    }

    fun removeLimit(packageName: String) {
        viewModelScope.launch { safely { designs.removeLimit(packageName) } }
    }

    fun useThePet(packageName: String) {
        viewModelScope.launch { safely { designs.useThePet(packageName) } }
    }

    // A design file that can't be deleted (a full or failing disk) leaves things as they were rather than crashing
    private suspend fun safely(block: suspend () -> Unit) = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Unit
    }

    private val previewOf = MutableStateFlow<String?>(null)

    /** The Block screen card of the sheet that is open; read again whenever a design is saved or removed. */
    val preview: StateFlow<BlockPreview?> = combine(previewOf, screens.changes) { pkg, _ -> pkg }
        .mapLatest { pkg -> pkg?.let { withContext(Dispatchers.IO) { readPreview(it) } } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Which app's sheet is open, or null. */
    fun previewFor(packageName: String?) {
        previewOf.value = packageName
    }

    // The last pet still drawn, so reopening a sheet doesn't load the pet's art again
    @Volatile private var petCache: Pair<String, ImageBitmap>? = null

    private suspend fun readPreview(packageName: String): BlockPreview {
        // A design that won't read is no design, as on the block screen
        val own = runCatching { screens.load(Owner.App(packageName)) }.getOrNull()
        val shared = runCatching { screens.load(Owner.Shared) }.getOrNull()
        val shown = when {
            own != null -> Shown.OWN
            shared != null -> Shown.SHARED
            else -> Shown.PET
        }
        val density = context.resources.displayMetrics.density
        val loaded = own ?: shared
        var design = loaded?.design
        val photo = loaded?.photo?.let { decodePhoto(it, (PREVIEW_SCREEN_H_DP * PREVIEW_SCALE * density).roundToInt()) }
        if (loaded?.photo != null && photo == null) design = design?.copy(background = Background.Colour(PALETTE[0]))
        return try {
            val picked = settings.picked.first()
            val limit = settings.dailyLimit.first()
            val count = reelDays.totalNow(LocalDate.now().toString())
            val still = if (shown == Shown.PET) {
                val px = (PREVIEW_PET_DP * PREVIEW_SCALE * density).roundToInt().coerceAtLeast(1)
                petStill(picked.ref, picked.framesShown, picked.edition, count, limit, px)
            } else {
                null
            }
            BlockPreview(packageName, shown, shared != null, design, photo, petName(picked.ref), still, count, limit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            BlockPreview(packageName, shown, shared != null, design, photo, SceneChoice.CAT.label, null, 0, 1)
        }
    }

    private fun petStill(ref: SceneRef, framesShown: Int?, edition: Int, count: Int, limit: Int, px: Int): ImageBitmap? {
        val key = "${ref.encode()}|$framesShown|$edition|$count|$limit|$px"
        petCache?.let { (k, still) -> if (k == key) return still }
        val still = try {
            SceneStill.one(context, ref, packs, px, count, limit, framesShown)?.asImageBitmap()
        } catch (e: Exception) {
            null
        } catch (e: OutOfMemoryError) {
            null
        } ?: return null
        petCache = key to still
        return still
    }

    // The picked scene's name, as the home names it; a pack that is gone plays the cat
    private fun petName(ref: SceneRef): String = when (ref) {
        is SceneRef.BuiltIn -> SceneChoice.from(ref).label
        is SceneRef.Installed -> packs.get(ref.localId)?.manifest?.name ?: SceneChoice.CAT.label
        is SceneRef.Lab -> ref.id
    }

    // At the preview's size: the long side of the picture still covers [needPx] either way up
    private fun decodePhoto(file: File, needPx: Int): ImageBitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val options = BitmapFactory.Options().apply { inSampleSize = photoSampleSize(bounds.outWidth, bounds.outHeight, needPx) }
        BitmapFactory.decodeFile(file.path, options)?.asImageBitmap()
    } catch (e: Exception) {
        null
    } catch (e: OutOfMemoryError) {
        null
    }

    // A failure in the package manager or the usage read shows an empty list, not a crash
    private fun loadSafely(limits: List<AppLimit>): LimitsState = try {
        load(limits)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        LimitsState(emptyList(), runCatching { usageSource.granted() }.getOrDefault(false))
    }

    private fun load(limits: List<AppLimit>): LimitsState {
        val installed = installedApps.list()
        val iconPx = (ICON_DP * context.resources.displayMetrics.density).roundToInt()
        for (app in installed) {
            if (iconCache.containsKey(app.packageName)) continue
            installedApps.icon(app.packageName, iconPx)?.let { iconCache[app.packageName] = it }
        }
        // With no limit set, nothing reads usage (battery); times show once the first limit exists.
        val used = if (limits.isEmpty() || !usageSource.granted()) null else usageToday.all(System.currentTimeMillis())
        // Access can be taken away mid-read and the read may then come back empty rather than null.
        val granted = usageSource.granted()
        val trusted = if (granted) used else null
        return LimitsState(rowsOf(installed, trusted, limits, exemptPackages(context)), granted)
    }
}

// Rows draw icons at 26 dp and the cards at 40 dp inside a circle; 32 keeps both sharp enough.
private const val ICON_DP = 32
