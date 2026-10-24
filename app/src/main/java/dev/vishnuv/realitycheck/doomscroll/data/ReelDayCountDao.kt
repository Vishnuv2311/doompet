package dev.vishnuv.realitycheck.doomscroll.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class ReelDayCountDao {

    @Query("INSERT OR IGNORE INTO reel_day_counts(day, packageName, count) VALUES(:day, :pkg, 0)")
    protected abstract suspend fun ensure(day: Long, pkg: String)

    @Query("UPDATE reel_day_counts SET count = count + 1 WHERE day = :day AND packageName = :pkg")
    protected abstract suspend fun bump(day: Long, pkg: String)

    @Query("SELECT * FROM reel_day_counts WHERE day = :day")
    abstract fun observeDay(day: Long): Flow<List<ReelDayCount>>

    @Query("SELECT COALESCE(SUM(count), 0) FROM reel_day_counts WHERE day = :day")
    abstract suspend fun total(day: Long): Int

    // Returns the new total for the day across all apps
    @Transaction
    open suspend fun increment(day: Long, pkg: String): Int {
        ensure(day, pkg)
        bump(day, pkg)
        return total(day)
    }
}
