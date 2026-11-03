package dev.vishnuv.realitycheck.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

// The daily limit from this day (ISO date) on, written only when the user changes it.
// `limit` is an SQL keyword, hence `dailyLimit`.
@Entity(tableName = "limit_days")
data class LimitDay(@PrimaryKey val day: String, val dailyLimit: Int)

// The row holding the limit from before the first recorded change
const val BEFORE_RECORDS = "0000-01-01"

@Dao
interface LimitDayDao {
    @Query("SELECT * FROM limit_days ORDER BY day")
    fun all(): Flow<List<LimitDay>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun set(row: LimitDay)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun setIfAbsent(row: LimitDay)

    // The first change also keeps the limit it replaced, for every day before it
    @Transaction
    suspend fun recordChange(today: String, old: Int, new: Int) {
        setIfAbsent(LimitDay(BEFORE_RECORDS, old))
        set(LimitDay(today, new))
    }
}

// The limit a day was judged by: today's is the setting, a past day's is the last change on or before
// it, and a day before every change takes the oldest row. ISO dates compare as strings.
fun limitOn(day: String, history: List<LimitDay>, current: Int, today: String): Int {
    if (day == today || history.isEmpty()) return current
    val sorted = history.sortedBy { it.day }
    return (sorted.lastOrNull { it.day <= day } ?: sorted.first()).dailyLimit
}
