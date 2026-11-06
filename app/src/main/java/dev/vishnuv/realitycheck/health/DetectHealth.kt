package dev.vishnuv.realitycheck.health

import android.content.Context
import android.content.pm.PackageManager
import dev.vishnuv.realitycheck.reel.Detectors
import dev.vishnuv.realitycheck.stats.StatEvent
import dev.vishnuv.realitycheck.stats.Stats

/**
 * How one reel app's detector did on one day. The reel apps rename their views in updates, and then counting
 * stops without a crash or an error: this is how we hear about it. Per app per day, one of:
 * - COUNTED: at least one reel counted.
 * - VIEWER_ONLY: the reel viewer was found but no reel could be told apart (an inner view or label changed).
 * - NOT_FOUND: the app was used a fair amount ([MIN_READS] reads) and the reel viewer was never found. Also
 *   what someone who only scrolls the home feed looks like, so it means something only as a jump in the share
 *   of NOT_FOUND days for one version of the reel app.
 * A day with fewer reads and nothing found says nothing and isn't logged.
 */
data class HealthDay(val reads: Int = 0, val viewer: Boolean = false, val toldApart: Boolean = false, val counted: Boolean = false) {
    fun result(): HealthResult? = when {
        counted -> HealthResult.COUNTED
        viewer -> HealthResult.VIEWER_ONLY
        reads >= MIN_READS -> HealthResult.NOT_FOUND
        else -> null
    }

    fun encode() = "$reads|${b(viewer)}|${b(toldApart)}|${b(counted)}"

    companion object {
        const val MIN_READS = 20

        fun decode(s: String?): HealthDay? {
            val p = s?.split('|')?.takeIf { it.size == 4 } ?: return null
            return HealthDay(p[0].toIntOrNull() ?: return null, p[1] == "1", p[2] == "1", p[3] == "1")
        }

        private fun b(v: Boolean) = if (v) "1" else "0"
    }
}

enum class HealthResult(val value: String) { COUNTED("counted"), VIEWER_ONLY("viewer_only"), NOT_FOUND("not_found") }

/**
 * Keeps today's [HealthDay] per reel app in memory and writes it to prefs only when something in it changes
 * meaning (a flag turns on, or reads reach [HealthDay.MIN_READS]): a few writes per app per day, never one per
 * read. Called from the service's reader thread; [flush] from DailyCheck.
 */
class DetectHealth(private val context: Context) {
    private val prefs by lazy { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    private val today = HashMap<String, HealthDay>() // key: day|package
    private val versions = HashMap<String, String>()

    @Synchronized
    fun onRead(day: String, pkg: String, viewer: Boolean, toldApart: Boolean) {
        update(day, pkg) { it.copy(reads = (it.reads + 1).coerceAtMost(HealthDay.MIN_READS), viewer = it.viewer || viewer, toldApart = it.toldApart || toldApart) }
    }

    @Synchronized
    fun onCounted(day: String, pkg: String) {
        update(day, pkg) { it.copy(counted = true) }
    }

    private fun update(day: String, pkg: String, change: (HealthDay) -> HealthDay) {
        val key = "$day|$pkg"
        val before = today[key] ?: HealthDay.decode(prefs.getString(key, null)) ?: HealthDay()
        val after = change(before)
        today[key] = after
        if (after.result() == before.result() && after.toldApart == before.toldApart) return
        if (today.size > MAX_KEYS) today.keys.filter { !it.startsWith("$day|") }.forEach(today::remove)
        prefs.edit().putString(key, after.encode()).putString("v|$key", version(pkg)).apply()
    }

    // The reel app's own version: what tells a broken update from a broken user. Read once per app per process.
    private fun version(pkg: String): String = versions.getOrPut(pkg) {
        try {
            context.packageManager.getPackageInfo(pkg, 0).versionName?.take(36) ?: "?"
        } catch (e: PackageManager.NameNotFoundException) {
            "?"
        }
    }

    /** Logs every finished day (before [todayIso]) once, then forgets it. */
    @Synchronized
    fun flush(todayIso: String) {
        val done = prefs.all.keys.filter { !it.startsWith("v|") && it.substringBefore('|') < todayIso }
        if (done.isEmpty()) return
        val edit = prefs.edit()
        for (key in done) {
            val day = HealthDay.decode(prefs.getString(key, null))
            val app = Detectors.shortName(key.substringAfter('|'))
            val result = day?.result()
            if (app != null && result != null) {
                Stats.log(StatEvent.DetectCheck(app, prefs.getString("v|$key", null) ?: "?", result.value))
            }
            edit.remove(key).remove("v|$key")
            today.remove(key)
        }
        edit.apply()
    }

    private companion object {
        const val PREFS = "detect_health"
        const val MAX_KEYS = 16
    }
}
