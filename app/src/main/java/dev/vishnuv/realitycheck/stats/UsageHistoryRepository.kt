package dev.vishnuv.realitycheck.stats

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.data.local.AppUsageDayDao
import dev.vishnuv.realitycheck.data.model.AppUsageDay
import dev.vishnuv.realitycheck.util.PermissionUtils
import dev.vishnuv.realitycheck.util.lastDays
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Daily foreground time per app. Android keeps raw usage events for only about ten days,
 * so [sync] copies recent days into Room and older days stay as the last sync saw them.
 */
@Singleton
class UsageHistoryRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: AppUsageDayDao,
) {
    private val mutex = Mutex()

    fun observeRange(from: Long, to: Long): Flow<List<AppUsageDay>> = dao.observeRange(from, to)

    suspend fun sync(now: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        if (!PermissionUtils.hasUsageStatsPermission(context)) return@withContext
        mutex.withLock {
            // One extra day in front only warms up the replay: a session open at its midnight can't be seen
            val warmUp = lastDays(now, SYNC_DAYS + 1).first()
            val usage = dailyUsage(readEvents(warmUp, now), warmUp, now)
            val rows = usage.filterKeys { it != warmUp }.flatMap { (day, apps) ->
                apps.map { (pkg, millis) -> AppUsageDay(day, pkg, millis) }
            }
            dao.upsert(rows)
            dao.deleteBefore(lastDays(now, KEEP_DAYS).first())
        }
    }

    private fun readEvents(from: Long, to: Long): Sequence<UsageEvent> = sequence {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val events = usm.queryEvents(from, to) ?: return@sequence
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            yield(UsageEvent(event.eventType, event.packageName, event.className, event.timeStamp))
        }
    }

    companion object {
        // Inside Android's event retention, so these days can always be rebuilt in full
        const val SYNC_DAYS = 7
        const val KEEP_DAYS = 365
    }
}
