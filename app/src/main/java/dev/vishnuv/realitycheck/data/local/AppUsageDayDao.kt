package dev.vishnuv.realitycheck.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import dev.vishnuv.realitycheck.data.model.AppUsageDay
import kotlinx.coroutines.flow.Flow

@Dao
interface AppUsageDayDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rows: List<AppUsageDay>)

    @Query("SELECT * FROM app_usage_days WHERE day >= :from AND day <= :to")
    fun observeRange(from: Long, to: Long): Flow<List<AppUsageDay>>

    @Query("DELETE FROM app_usage_days WHERE day < :day")
    suspend fun deleteBefore(day: Long)
}
