package dev.vishnuv.realitycheck.doomscroll.data

import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReelCountRepository @Inject constructor(
    private val dao: ReelDayCountDao
) {
    suspend fun increment(day: Long, packageName: String): Int = dao.increment(day, packageName)

    fun observeDay(day: Long): Flow<List<ReelDayCount>> = dao.observeDay(day)

    suspend fun total(day: Long): Int = dao.total(day)
}
