package dev.vishnuv.realitycheck.limits

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.util.PermissionUtils
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

// How far before midnight to read, so an app open across midnight is known to be in front at 00:00
const val WARM_UP_MS = 6 * 3_600_000L

data class UsageEvent(val type: Int, val packageName: String, val className: String?, val time: Long)

interface UsageSource {
    fun granted(): Boolean

    // Events with time in [from, to), oldest first. Blocks while the sequence is read.
    fun events(from: Long, to: Long): Sequence<UsageEvent>
}

class AndroidUsageSource @Inject constructor(
    @ApplicationContext private val context: Context,
) : UsageSource {

    override fun granted() = PermissionUtils.hasUsageStatsPermission(context)

    override fun events(from: Long, to: Long): Sequence<UsageEvent> = sequence {
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val events = try {
            manager.queryEvents(from, to)
        } catch (_: SecurityException) {
            null // access was taken away between granted() and now
        } ?: return@sequence
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            yield(UsageEvent(event.eventType, event.packageName, event.className, event.timeStamp))
        }
    }
}

fun startOfDay(now: Long, zone: ZoneId): Long =
    Instant.ofEpochMilli(now).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()

/**
 * Today's foreground time per app, read from usage events when asked. It keeps nothing between calls,
 * so a day rolling over or the clock changing can't leave it wrong. Both reads block: call them on
 * Dispatchers.IO. Both give null without usage access.
 */
class UsageToday(private val source: UsageSource, private val zone: () -> ZoneId) {

    fun used(packageName: String, now: Long): Long? =
        read(now)?.usageMillis(packageName, now)

    fun all(now: Long): Map<String, Long>? =
        read(now)?.snapshot(now)

    private fun read(now: Long): ForegroundUsageTracker? {
        if (!source.granted()) return null
        val midnight = startOfDay(now, zone())
        val tracker = ForegroundUsageTracker()
        feed(tracker, midnight - WARM_UP_MS, midnight)
        tracker.startDay(midnight)
        feed(tracker, midnight, now)
        return tracker
    }

    private fun feed(tracker: ForegroundUsageTracker, from: Long, to: Long) {
        for (e in source.events(from, to)) tracker.onEvent(e.type, e.packageName, e.className, e.time)
    }
}
