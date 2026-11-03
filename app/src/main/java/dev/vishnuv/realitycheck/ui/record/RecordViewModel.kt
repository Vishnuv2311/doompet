package dev.vishnuv.realitycheck.ui.record

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.data.LimitDay
import dev.vishnuv.realitycheck.data.LimitDayDao
import dev.vishnuv.realitycheck.data.ReelDay
import dev.vishnuv.realitycheck.data.ReelDayDao
import dev.vishnuv.realitycheck.data.SettingsRepository
import dev.vishnuv.realitycheck.data.WatchDayDao
import dev.vishnuv.realitycheck.data.limitOn
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.ui.home.dayFlow
import java.time.LocalDate
import java.time.ZonedDateTime
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class RecordViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    reelDays: ReelDayDao,
    watchDays: WatchDayDao,
    limitDays: LimitDayDao,
    settings: SettingsRepository,
    private val store: PackStore,
) : ViewModel() {
    // Bumped when the screen comes back, so the day is read again after the phone slept through midnight
    private val resumes = MutableStateFlow(0)
    private val cellPx = MutableStateFlow(0)

    private val day = dayFlow(resumes) { ZonedDateTime.now() }

    // The 28 days ending today; null until Room and DataStore have answered
    val record: StateFlow<Record?> = day.flatMapLatest { d ->
        val today = LocalDate.parse(d)
        val from = today.minusDays((RECORD_DAYS - 1).toLong()).toString()
        combine(
            reelDays.between(from, d),
            watchDays.between(from, d),
            reelDays.firstDay(),
            watchDays.firstDay(),
            limitDays.all(),
            settings.dailyLimit,
        ) { values ->
            @Suppress("UNCHECKED_CAST")
            val rows = values[0] as List<ReelDay>
            @Suppress("UNCHECKED_CAST")
            val watched = values[1] as List<String>
            val firstReel = values[2] as String?
            val firstWatch = values[3] as String?
            @Suppress("UNCHECKED_CAST")
            val history = values[4] as List<LimitDay>
            val limit = values[5] as Int
            record(
                today = today,
                rows = rows,
                watchDays = watched.toSet(),
                firstDay = listOfNotNull(firstReel, firstWatch).minOrNull(),
                limitOn = { limitOn(it.toString(), history, limit, d) },
            )
        }
    }.map<Record, Record?> { it }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // The picked scene's stills at the cell's size; null until the grid has been measured and decoded
    val faces: StateFlow<DayFaces?> = combine(settings.picked.distinctUntilChanged(), cellPx.filter { it > 0 }) { picked, px -> picked to px }
        .mapLatest { (picked, px) ->
            // A scene that can't be drawn leaves the cells without faces; it doesn't end the flow
            try {
                withContext(Dispatchers.IO) { loadFaces(context, picked.ref, store, px, picked.framesShown) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setCellPx(px: Int) {
        cellPx.value = px
    }

    fun resumed() {
        resumes.value++
    }
}
