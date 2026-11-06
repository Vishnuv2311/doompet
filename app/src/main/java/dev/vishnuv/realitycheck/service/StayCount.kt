package dev.vishnuv.realitycheck.service

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * What the overlay counts during one stay in a reel app (from the app coming to the front until it leaves, the
 * lock screen included). A stay that runs past midnight keeps counting up from the day it began, so the pet isn't
 * revived mid-scroll (owner's decision, 2026-11-06). The database still files each reel under its own day, and
 * Home, the widget, the notes and the next stay count from midnight.
 */
class StayCount(private var day: String) {
    private val lock = Mutex()
    private var carried = 0

    /** [todayCount] is today's total; [dayTotal] reads an earlier day's, once per midnight crossed. */
    suspend fun shown(today: String, todayCount: Int, dayTotal: suspend (String) -> Int): Int = lock.withLock {
        if (today != day) {
            carried += dayTotal(day)
            day = today
        }
        carried + todayCount
    }
}
