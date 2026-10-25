package dev.vishnuv.realitycheck.doomscroll.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class ReelDayCountDao {

    @Query("INSERT OR IGNORE INTO reel_day_counts(day, packageName, count, damage) VALUES(:day, :pkg, 0, 0)")
    protected abstract suspend fun ensure(day: Long, pkg: String)

    @Query("UPDATE reel_day_counts SET count = count + 1, damage = damage + :damage WHERE day = :day AND packageName = :pkg")
    protected abstract suspend fun bump(day: Long, pkg: String, damage: Int)

    @Query("SELECT * FROM reel_day_counts WHERE day = :day")
    abstract fun observeDay(day: Long): Flow<List<ReelDayCount>>

    @Query("SELECT * FROM reel_day_counts WHERE day >= :from AND day <= :to")
    abstract fun observeRange(from: Long, to: Long): Flow<List<ReelDayCount>>

    @Query("SELECT COALESCE(SUM(count), 0) AS count, COALESCE(SUM(damage), 0) AS damage FROM reel_day_counts WHERE day = :day")
    abstract suspend fun totals(day: Long): DayTotals

    // One reel and its damage land together; returns the new totals for the day across all apps
    @Transaction
    open suspend fun increment(day: Long, pkg: String, damage: Int): DayTotals {
        ensure(day, pkg)
        bump(day, pkg, damage)
        return totals(day)
    }
}
