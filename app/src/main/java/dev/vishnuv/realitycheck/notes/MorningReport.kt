package dev.vishnuv.realitycheck.notes

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import dev.vishnuv.realitycheck.data.LimitDayDao
import dev.vishnuv.realitycheck.data.ReelDayDao
import dev.vishnuv.realitycheck.data.SettingsRepository
import dev.vishnuv.realitycheck.data.WatchDayDao
import dev.vishnuv.realitycheck.data.limitOn
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.stats.Stats
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/**
 * Each morning at 9:00: how yesterday went, in the pet's voice (channel "morning"). Only after setup, and only
 * for a day the service was watching, so a phone that wasn't tracking gets no made-up report. A 24-hour job that
 * first runs at the next 9:00; Android may run it a little late when the phone is asleep, never early.
 */
class MorningReport(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Deps {
        fun settings(): SettingsRepository
        fun reelDays(): ReelDayDao
        fun limitDays(): LimitDayDao
        fun watchDays(): WatchDayDao
        fun packs(): PackStore
    }

    override suspend fun doWork(): Result {
        try {
            report()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Stats.error("morning report", e)
        }
        return Result.success()
    }

    private suspend fun report() {
        if (!PetNotes.allowed(applicationContext)) return
        val d = EntryPointAccessors.fromApplication(applicationContext, Deps::class.java)
        if (!d.settings().firstLaunch.first().done) return
        val today = LocalDate.now()
        val yesterday = today.minusDays(1).toString()
        if (yesterday !in d.watchDays().between(yesterday, yesterday).first()) return
        val count = d.reelDays().totalNow(yesterday)
        val limit = limitOn(yesterday, d.limitDays().all().first(), d.settings().dailyLimit.first(), today.toString())
        val (ref, framesShown) = d.settings().picked.first()
        val name = PetLook.name(ref, d.packs())
        val note = morningNote(name, count, limit)
        val size = (PICTURE_DP * applicationContext.resources.displayMetrics.density).toInt()
        PetNotes.morning(applicationContext, note, PetLook.still(applicationContext, ref, d.packs(), framesShown, count, limit, size))
    }

    companion object {
        private const val NAME = "morning-report"
        private const val PICTURE_DP = 64

        // From Application.onCreate. KEEP: an app start never moves the booked morning.
        fun book(context: Context) {
            val delay = untilNextMorning(ZonedDateTime.now()).toMillis()
            val request = PeriodicWorkRequestBuilder<MorningReport>(24, TimeUnit.HOURS)
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
