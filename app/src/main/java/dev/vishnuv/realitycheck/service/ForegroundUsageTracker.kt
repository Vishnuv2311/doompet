package dev.vishnuv.realitycheck.service

import android.app.usage.UsageEvents.Event

/**
 * Builds today's foreground time per app from a stream of UsageEvents.
 * Unlike UsageStats.totalTimeInForeground, this includes the session still in progress,
 * so an app is blocked as soon as its limit is reached, not when the user leaves it.
 */
class ForegroundUsageTracker {
    var foregroundPackage: String? = null
        private set
    var dayStart = 0L
        private set

    private var foregroundClass: String? = null
    private var sessionStart = 0L
    private val closedUsage = mutableMapOf<String, Long>()

    fun startDay(dayStart: Long) {
        this.dayStart = dayStart
        closedUsage.clear()
        if (sessionStart < dayStart) sessionStart = dayStart
    }

    fun onEvent(type: Int, packageName: String, className: String?, time: Long) {
        when (type) {
            Event.ACTIVITY_RESUMED -> {
                if (packageName != foregroundPackage) {
                    closeSession(time)
                    foregroundPackage = packageName
                    sessionStart = time
                }
                foregroundClass = className
            }
            // Only the pause of the latest resumed activity ends the session; pauses can arrive late
            Event.ACTIVITY_PAUSED -> {
                if (packageName == foregroundPackage && className == foregroundClass) closeSession(time)
            }
            Event.DEVICE_SHUTDOWN -> closeSession(time)
            Event.DEVICE_STARTUP -> {
                foregroundPackage = null
                foregroundClass = null
            }
        }
    }

    fun usageMillis(packageName: String, now: Long): Long {
        val closed = closedUsage[packageName] ?: 0L
        return if (packageName == foregroundPackage) closed + (now - sessionStart).coerceAtLeast(0) else closed
    }

    // Every app used since the day started, with the open session cut off at now
    fun snapshot(now: Long): Map<String, Long> {
        val all = closedUsage.keys + listOfNotNull(foregroundPackage)
        return all.associateWith { usageMillis(it, now) }.filterValues { it > 0 }
    }

    private fun closeSession(time: Long) {
        val pkg = foregroundPackage ?: return
        closedUsage[pkg] = (closedUsage[pkg] ?: 0L) + (time - sessionStart).coerceAtLeast(0)
        foregroundPackage = null
        foregroundClass = null
    }
}
