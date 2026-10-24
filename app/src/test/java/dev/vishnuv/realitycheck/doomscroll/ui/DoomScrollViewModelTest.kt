package dev.vishnuv.realitycheck.doomscroll.ui

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import dev.vishnuv.realitycheck.doomscroll.data.DoomScrollSettingsRepository
import dev.vishnuv.realitycheck.doomscroll.data.ReelCountRepository
import dev.vishnuv.realitycheck.doomscroll.data.ReelDayCount
import dev.vishnuv.realitycheck.doomscroll.data.ReelDayCountDao
import dev.vishnuv.realitycheck.util.startOfDay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class DoomScrollViewModelTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val today = startOfDay(System.currentTimeMillis())

    private class FakeDao(rows: List<ReelDayCount>) : ReelDayCountDao() {
        val rows = MutableStateFlow(rows)
        override suspend fun ensure(day: Long, pkg: String) = Unit
        override suspend fun bump(day: Long, pkg: String) = Unit
        override fun observeDay(day: Long): Flow<List<ReelDayCount>> = rows.map { r -> r.filter { it.day == day } }
        override suspend fun total(day: Long): Int = rows.value.filter { it.day == day }.sumOf { it.count }
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(rows: List<ReelDayCount> = emptyList()): Pair<DoomScrollViewModel, DoomScrollSettingsRepository> {
        val settings = DoomScrollSettingsRepository(PreferenceDataStoreFactory.create { tmp.newFile("s.preferences_pb").also { it.delete() } })
        return DoomScrollViewModel(ReelCountRepository(FakeDao(rows)), settings) to settings
    }

    @Test
    fun `setLimit clamps to 5 to 500`() = runTest {
        val (vm, settings) = viewModel()
        vm.setLimit(1000).join()
        assertEquals(500, settings.settings.first().dailyLimit)
        vm.setLimit(1).join()
        assertEquals(5, settings.settings.first().dailyLimit)
    }

    @Test
    fun `ui state reflects dead when diedOnDay is today`() = runTest {
        val (vm, settings) = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        settings.setDiedOnDay(today)
        assertTrue(vm.uiState.first { it.settings.diedOnDay == today }.animalState.dead)
    }

    @Test
    fun `perApp sums by package`() = runTest {
        val rows = listOf(
            ReelDayCount(today, "com.google.android.youtube", 7),
            ReelDayCount(today, "com.instagram.android", 3),
            ReelDayCount(today - 86_400_000L, "com.instagram.android", 50),
        )
        val (vm, _) = viewModel(rows)
        backgroundScope.launch { vm.uiState.collect {} }
        val state = vm.uiState.first { it.todayTotal > 0 }
        assertEquals(10, state.todayTotal)
        assertEquals(mapOf("com.google.android.youtube" to 7, "com.instagram.android" to 3), state.perApp)
    }
}
