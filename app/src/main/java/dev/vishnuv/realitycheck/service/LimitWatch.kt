package dev.vishnuv.realitycheck.service

import dev.vishnuv.realitycheck.limits.Verdict
import dev.vishnuv.realitycheck.limits.verdict
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Closes a limited app when its time is up, from the app-in-front changes ReelService already hears.
 * Battery: an app with no limit costs a map lookup. A limited app costs one usage read when it comes to
 * the front and one more each time its timer runs out. Nothing polls. onFront, release and every check
 * run on the scope's thread (the main thread in the service).
 */
class LimitWatch(
    private val scope: CoroutineScope,                    // Dispatchers.Main in the service: delay() is a Handler post, uptime-based, so it never wakes a sleeping phone
    limits: Flow<Map<String, Int>>,                       // AppLimitDao.all() mapped to packageName -> minutes
    private val usedToday: suspend (String) -> Long?,     // UsageToday.used on Dispatchers.IO; null without usage access
    private val exempt: (String) -> Boolean,              // evaluated only for a limited app
    private val block: (packageName: String, usedMs: Long, limitMinutes: Int) -> Unit,
) {
    private var byApp: Map<String, Int> = emptyMap() // the latest limits
    private var front: String? = null
    private var check: Job? = null

    private val collector = scope.launch {
        limits.collect { new ->
            val old = byApp
            byApp = new
            // Only a change to the front app's own limit needs a new look
            val pkg = front ?: return@collect
            if (new[pkg] != old[pkg]) recheck(pkg)
        }
    }

    fun onFront(packageName: String) {
        front = packageName
        recheck(packageName)
    }

    fun release() {
        check?.cancel()
        collector.cancel()
        front = null
    }

    private fun recheck(pkg: String) {
        check?.cancel()
        check = null
        if (pkg !in byApp) return // no limit: no read, no timer
        check = scope.launch {
            while (true) {
                if (exempt(pkg)) return@launch
                val used = usedToday(pkg)
                // The user may have left while the read ran, or the limit changed or went away
                if (!isActive || front != pkg) return@launch
                when (val v = verdict(byApp[pkg], used, exempt = false)) {
                    Verdict.Free -> return@launch
                    is Verdict.Block -> return@launch block(pkg, v.usedMs, v.limitMinutes)
                    is Verdict.CheckIn -> delay(v.afterMs)
                }
                if (front != pkg) return@launch
            }
        }
    }
}
