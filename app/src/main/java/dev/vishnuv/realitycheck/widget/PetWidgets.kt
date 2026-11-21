package dev.vishnuv.realitycheck.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.data.ReelDayDao
import dev.vishnuv.realitycheck.data.SettingsRepository
import dev.vishnuv.realitycheck.notes.PetLook
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.stats.StatEvent
import dev.vishnuv.realitycheck.stats.Stats
import dev.vishnuv.realitycheck.ui.MainActivity
import dev.vishnuv.realitycheck.ui.home.Today
import dev.vishnuv.realitycheck.ui.home.millisToMidnight
import dev.vishnuv.realitycheck.ui.home.endingOf
import dev.vishnuv.realitycheck.util.PermissionUtils
import dev.vishnuv.realitycheck.util.Watch
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Reels watched inside a static progress ring, with the picked scene and its stage line.
 * Stretching wide places the line beside the ring (Android 12+ selects the layout as it is resized).
 *
 * Battery: nothing runs for it on a timer. It's redrawn when a counted reel changes the stage (a few times a
 * day; the picture is decoded only then), when a counted reel changes the numbers (at most once a minute,
 * WidgetPace), at midnight (one non-waking alarm), when the app is left (a new scene or limit) and when the
 * launcher asks. Without a widget on the home screen, a counted reel costs one cached boolean.
 */
object PetWidgets {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Deps {
        fun reelDays(): ReelDayDao
        fun settings(): SettingsRepository
        fun packs(): PackStore
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Mutex()
    private val main = Handler(Looper.getMainLooper())
    private val pace = WidgetPace()

    @Volatile private var installed: Boolean? = null

    // The last picture drawn, and what it was drawn for (scene, frames shown, edition, stage, size)
    private var pictureKey: String? = null
    private var picture: Bitmap? = null

    // The pet is a 28 dp badge beside the title (both layouts); 32 dp keeps it sharp and small to send
    private const val PICTURE_DP = 32
    // The wide layout from this width (dp); below it, the portrait
    private const val WIDE_DP = 220f

    private fun component(context: Context) = ComponentName(context, PetWidgetReceiver::class.java)

    private fun ids(context: Context): IntArray = AppWidgetManager.getInstance(context).getAppWidgetIds(component(context))

    fun hasWidgets(context: Context): Boolean = installed ?: ids(context).isNotEmpty().also { installed = it }

    // Widgets came or went (the receiver's callbacks)
    internal fun forget() {
        installed = null
    }

    /** From the reel service after each counted reel. */
    fun onCount(context: Context, count: Int, limit: Int) {
        if (!hasWidgets(context)) return
        val app = context.applicationContext
        when (val d = pace.onCount(Today(count, limit, "", true).stage, SystemClock.elapsedRealtime(), count > limit.coerceAtLeast(1))) {
            WidgetPace.Do.Now -> refresh(app)
            is WidgetPace.Do.At -> main.postAtTime({ refresh(app) }, PACE_TOKEN, uptimeFor(d.timeMs))
            WidgetPace.Do.Nothing -> {}
        }
    }

    // WidgetPace counts in elapsedRealtime; Handler in uptime
    private fun uptimeFor(elapsedMs: Long) = SystemClock.uptimeMillis() + (elapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0)

    private val PACE_TOKEN = Any()

    /** Redraws every widget. Safe from any thread; calls in a burst are drawn one after another. */
    fun refresh(context: Context) {
        val app = context.applicationContext
        if (!hasWidgets(app)) return
        scope.launch {
            try {
                lock.withLock { draw(app) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Stats.error("widget not drawn", e)
            }
        }
    }

    private suspend fun draw(context: Context) {
        val ids = ids(context)
        installed = ids.isNotEmpty()
        if (ids.isEmpty()) return
        val d = EntryPointAccessors.fromApplication(context, Deps::class.java)
        val count = d.reelDays().totalNow(LocalDate.now().toString())
        val limit = d.settings().dailyLimit.first()
        val picked = d.settings().picked.first()
        val name = PetLook.name(picked.ref, d.packs())
        // Listed isn't enough: a service the phone stopped stays listed as on (ServiceLink). The service redraws this
        // as it connects, so a draw that lands just before then is put right within a moment.
        val face = widgetFace(count, limit, name, PermissionUtils.watch(context) == Watch.ON, context.getString(R.string.widget_not_watching), endingOf(picked.ref))
        val size = (PICTURE_DP * context.resources.displayMetrics.density).toInt()
        val key = "${picked.ref.encode()}|${picked.framesShown}|${picked.edition}|${face.stage}|$size"
        if (key != pictureKey) {
            picture = PetLook.still(context, picked.ref, d.packs(), picked.framesShown, count, limit, size)
            pictureKey = key
        }
        val manager = AppWidgetManager.getInstance(context)
        val dial = healthDial(context, face.watchedFraction, face.overLimit)
        for (id in ids) manager.updateAppWidget(id, views(context, face, picture, dial, manager.getAppWidgetOptions(id)))
        pace.drawn(face.stage, SystemClock.elapsedRealtime(), face.overLimit)
    }

    private fun views(context: Context, face: WidgetFace, picture: Bitmap?, dial: Bitmap, options: Bundle): RemoteViews {
        val small = layout(context, R.layout.widget_pet_small, face, picture, dial, wide = false)
        val wide = layout(context, R.layout.widget_pet_wide, face, picture, dial, wide = true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return RemoteViews(mapOf(SizeF(100f, 100f) to small, SizeF(WIDE_DP, 100f) to wide))
        }
        val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        return if (width >= WIDE_DP) wide else small
    }

    private fun layout(context: Context, layout: Int, face: WidgetFace, picture: Bitmap?, dial: Bitmap, wide: Boolean): RemoteViews =
        RemoteViews(context.packageName, layout).apply {
            if (picture != null) setImageViewBitmap(R.id.widget_pet, picture) else setImageViewResource(R.id.widget_pet, R.mipmap.ic_launcher)
            setImageViewBitmap(R.id.widget_dial, dial)
            setTextViewText(R.id.widget_name, context.getString(R.string.widget_dial_title))
            setTextViewText(R.id.widget_watched, if (face.watching) java.text.NumberFormat.getIntegerInstance().format(face.watched) else context.getString(R.string.widget_dial_none))
            setTextViewText(R.id.widget_total, if (face.watching) context.getString(R.string.widget_dial_total, face.limit) else context.getString(R.string.widget_dial_off))
            setTextViewText(R.id.widget_line, face.line)
            if (wide) {
                setTextViewText(R.id.widget_health, when {
                    !face.watching -> context.getString(R.string.widget_dial_reconnect)
                    face.dead -> face.health
                    else -> context.getString(R.string.widget_dial_every_reel)
                })
            }
            val numbers = if (face.watching) {
                context.resources.getQuantityString(R.plurals.widget_dial_accessibility, face.watched, face.watched, face.limit)
            } else {
                context.getString(R.string.widget_dial_reconnect)
            }
            setContentDescription(R.id.widget_root, "${face.name}. ${face.line} $numbers")
            setOnClickPendingIntent(R.id.widget_root, openApp(context))
            if (!wide) setViewVisibility(R.id.widget_line, if (face.line.isEmpty()) View.GONE else View.VISIBLE)
        }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /**
     * One alarm just after midnight, so a widget left alone shows the new day. RTC, not RTC_WAKEUP: it never wakes
     * the phone, and goes off the next time the phone is awake. Booked again each midnight; none without widgets.
     */
    fun bookMidnight(context: Context) {
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, PetWidgetEvents::class.java).setAction(PetWidgetEvents.MIDNIGHT),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        if (!hasWidgets(context)) {
            alarm.cancel(pending)
            return
        }
        alarm.set(AlarmManager.RTC, System.currentTimeMillis() + millisToMidnight(ZonedDateTime.now()) + 5_000, pending)
    }

    /** Asks the launcher to put the widget on the home screen. False when the launcher can't. */
    fun requestPin(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        if (!manager.isRequestPinAppWidgetSupported) return false
        val added = PendingIntent.getBroadcast(
            context,
            1,
            Intent(context, PetWidgetEvents::class.java).setAction(PetWidgetEvents.PINNED),
            // Mutable: the launcher fills in the new widget's id
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0) or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return manager.requestPinAppWidget(component(context), null, added)
    }

    fun canPin(context: Context): Boolean = AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported
}

// What the launcher calls: widgets added, resized, removed
class PetWidgetReceiver : AppWidgetProvider() {
    // Exported for the launcher, so any app can send it an update. On Android 8 to 12 the first read of the extras
    // loads them all, and one holding a class this app doesn't have throws, which would take the process (the reel
    // service with it) down. Such an intent isn't the launcher's, so it is dropped. From Android 13 extras load lazily.
    override fun onReceive(context: Context, intent: Intent) {
        if (!extrasReadable(intent)) return
        super.onReceive(context, intent)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        PetWidgets.forget()
        PetWidgets.refresh(context)
        PetWidgets.bookMidnight(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        PetWidgets.refresh(context)
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        PetWidgets.forget()
    }

    override fun onDisabled(context: Context) {
        PetWidgets.forget()
        PetWidgets.bookMidnight(context)
    }
}

// Whether the intent's extras can be read; a bundle that won't unparcel (BadParcelableException, a missing class) can't
internal fun extrasReadable(intent: Intent): Boolean = runCatching { intent.extras?.size() }.isSuccess

// The app's own broadcasts (not exported): the midnight alarm and "the widget was added"
class PetWidgetEvents : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            MIDNIGHT -> {
                PetWidgets.refresh(context)
                PetWidgets.bookMidnight(context)
            }
            PINNED -> {
                PetWidgets.forget()
                Stats.log(StatEvent.WidgetAdded)
            }
        }
    }

    companion object {
        const val MIDNIGHT = "dev.vishnuv.realitycheck.widget.MIDNIGHT"
        const val PINNED = "dev.vishnuv.realitycheck.widget.PINNED"
    }
}
