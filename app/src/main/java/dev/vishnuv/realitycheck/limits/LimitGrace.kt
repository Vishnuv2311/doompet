package dev.vishnuv.realitycheck.limits

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

const val OPEN_WAIT_S = 5
const val OPEN_GRACE_MIN = 15
const val OPENS_PER_DAY = 3
const val WARN_BEFORE_MS = 60_000L

/**
 * "Open anyway": a limited app runs OPEN_GRACE_MIN minutes, OPENS_PER_DAY times a day per app. Pure, so it
 * is tested on the JVM. [saved] maps "<date>|<pkg>" to the opens used; entries for other dates are dropped
 * on each write. The running openings live here only, as the clock reading they end at.
 */
class GraceBook(private val saved: MutableMap<String, Int>) {
    private val endsAt = HashMap<String, Long>()

    fun opensLeft(pkg: String, date: String): Int = (OPENS_PER_DAY - (saved[key(date, pkg)] ?: 0)).coerceAtLeast(0)

    fun open(pkg: String, date: String, nowMs: Long): Boolean {
        if (opensLeft(pkg, date) == 0) return false
        val k = key(date, pkg)
        val used = (saved[k] ?: 0) + 1
        saved.keys.removeAll { !it.startsWith("$date|") }
        saved[k] = used
        endsAt[pkg] = nowMs + OPEN_GRACE_MIN * 60_000L
        return true
    }

    fun leftMs(pkg: String, nowMs: Long): Long = ((endsAt[pkg] ?: return 0L) - nowMs).coerceAtLeast(0L)

    private fun key(date: String, pkg: String) = "$date|$pkg"
}

/**
 * The counts persist in SharedPreferences "limit_grace", so a process death can't hand out extra opens. The
 * running openings are in memory (elapsedRealtime), so a process death ends an opening early (accepted).
 * Battery: a map lookup per check; the preferences are written only when someone taps Open.
 */
@Singleton
class LimitGrace @Inject constructor(@ApplicationContext context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("limit_grace", Context.MODE_PRIVATE)
    private val saved = HashMap<String, Int>().also { m -> prefs.all.forEach { (k, v) -> if (v is Int) m[k] = v } }
    private val book = GraceBook(saved)

    @Synchronized fun opensLeft(pkg: String): Int = book.opensLeft(pkg, today())

    @Synchronized fun open(pkg: String): Boolean {
        val ok = book.open(pkg, today(), SystemClock.elapsedRealtime())
        if (ok) prefs.edit().clear().apply { saved.forEach { (k, v) -> putInt(k, v) } }.apply()
        return ok
    }

    @Synchronized fun leftMs(pkg: String): Long = book.leftMs(pkg, SystemClock.elapsedRealtime())

    private fun today() = LocalDate.now().toString()
}
