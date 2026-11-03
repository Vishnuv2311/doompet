package dev.vishnuv.realitycheck.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

// One row for each day (ISO date, like ReelDay.day) the service was connected, so a quiet day
// can be told from a day DoomPet wasn't watching
@Entity(tableName = "watch_days")
data class WatchDay(@PrimaryKey val day: String)

@Dao
interface WatchDayDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun mark(row: WatchDay)

    @Query("SELECT day FROM watch_days WHERE day >= :from AND day <= :to")
    fun between(from: String, to: String): Flow<List<String>>

    @Query("SELECT MIN(day) FROM watch_days")
    fun firstDay(): Flow<String?>
}

// Lets the service write a day once: true the first time, and again when the day differs from the
// last one that returned true. The service calls shouldWrite on the main thread and forget from the IO
// thread that failed to write, so the field is volatile; a race at worst writes a day twice, which is ignored.
class WatchGuard {
    @Volatile private var last = NONE

    fun shouldWrite(epochDay: Long): Boolean {
        if (epochDay == last) return false
        last = epochDay
        return true
    }

    // After a failed write, so the next call tries the day again
    fun forget() {
        last = NONE
    }

    private companion object {
        const val NONE = Long.MIN_VALUE
    }
}
