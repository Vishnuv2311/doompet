package dev.vishnuv.realitycheck.doomscroll.data

import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReelCountRepository @Inject constructor(
    private val dao: ReelDayCountDao
) {
    suspend fun increment(day: Long, packageName: String, damage: Int): DayTotals = dao.increment(day, packageName, damage)

    fun observeDay(day: Long): Flow<List<ReelDayCount>> = dao.observeDay(day)

    fun observeRange(from: Long, to: Long): Flow<List<ReelDayCount>> = dao.observeRange(from, to)

    suspend fun totals(day: Long): DayTotals = dao.totals(day)
}
