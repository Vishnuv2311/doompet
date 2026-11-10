package dev.vishnuv.realitycheck.ui.record

import dev.vishnuv.realitycheck.data.ReelDay
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordTest {
    private val today = LocalDate.of(2026, 11, 3) // a Tuesday
    private val ig = "com.instagram.android"
    private val yt = "com.google.android.youtube"

    private fun row(day: String, count: Int, pkg: String = ig) = ReelDay(day, pkg, count)

    private fun rec(
        rows: List<ReelDay> = emptyList(),
        watch: Set<String> = emptySet(),
        firstDay: String? = "2026-10-07",
        limit: (LocalDate) -> Int = { 30 },
        on: LocalDate = today,
    ) = record(on, rows, watch, firstDay, limit)

    private fun Record.day(iso: String) = days.first { it.date.toString() == iso }

    @Test fun pastDayJudgedByItsOwnLimit() {
        val rows = listOf(row("2026-10-31", 45))
        val own = rec(rows, limit = { if (it == LocalDate.of(2026, 10, 31)) 50 else 30 })
        assertFalse(own.day("2026-10-31").dead)
        assertTrue(own.day("2026-10-31").survived)
        val same = rec(rows, limit = { 30 })
        assertTrue(same.day("2026-10-31").dead)
    }

    @Test fun todayIsNotJudgedUntilItEnds() {
        val mid = rec(listOf(row("2026-11-03", 18))).days.last()
        assertFalse(mid.decided)
        assertFalse(mid.survived)
        val over = rec(listOf(row("2026-11-03", 34))).days.last()
        assertTrue(over.decided)
        assertFalse(over.survived)
        assertTrue(over.dead)
    }

    @Test fun survivedAndLongest() {
        val r = rec(
            rows = listOf(
                row("2026-10-28", 5), row("2026-10-29", 5), row("2026-10-30", 45),
                row("2026-10-31", 5), row("2026-11-01", 5), row("2026-11-02", 5), row("2026-11-03", 5),
            ),
            firstDay = "2026-10-28",
        )
        assertEquals(5, r.survived)
        assertEquals(6, r.decided)
        assertEquals(3, r.longestSurvival)
    }

    @Test fun zeroReelsWatchedIsSurvived() {
        val d = rec(watch = setOf("2026-11-01")).day("2026-11-01")
        assertTrue(d.watched)
        assertTrue(d.decided)
        assertTrue(d.survived)
        assertEquals(FaceKind.ALIVE, faceKindOf(d))
    }

    @Test fun zeroReelsUnwatchedIsNotWatching() {
        val r = rec(rows = listOf(row("2026-11-02", 3)))
        val d = r.day("2026-11-01")
        assertTrue(d.notWatching)
        assertFalse(d.decided)
        assertFalse(d.survived)
        assertFalse(d.dead)
        assertEquals(FaceKind.NOT_WATCHING, faceKindOf(d))
        assertEquals(r.days.count { it.notWatching }, r.notWatching)
        val withReels = r.day("2026-11-02")
        assertTrue(withReels.watched)
        assertFalse(withReels.notWatching)
        assertEquals(FaceKind.ALIVE, faceKindOf(withReels))
        val one = rec(rows = listOf(row("2026-10-31", 3), row("2026-11-02", 3)), firstDay = "2026-10-31")
        assertEquals(1, one.notWatching)
    }

    @Test fun notWatchingIsSkippedNotBroken() {
        val r = rec(
            rows = listOf(
                row("2026-10-28", 5), row("2026-10-29", 5),
                row("2026-10-31", 5), row("2026-11-01", 5), row("2026-11-02", 45), row("2026-11-03", 5),
            ),
            firstDay = "2026-10-28",
        )
        assertTrue(r.day("2026-10-30").notWatching)
        assertEquals(4, r.longestSurvival)
        assertEquals(4, r.survived)
        assertEquals(5, r.decided)
        assertEquals("Survived 4 of 5 days", survivedLine(r))
    }

    @Test fun daysBeforeTheUpdateReadNotWatching() {
        val rows = listOf(row("2026-10-20", 12), row("2026-10-25", 3), row("2026-11-01", 40))
        val r = rec(rows, watch = emptySet(), firstDay = "2026-10-13")
        for (d in r.days.filter { it.tracked && !it.isToday }) {
            if (d.count > 0) assertFalse(d.date.toString(), d.notWatching)
            else assertEquals(d.date.toString(), FaceKind.NOT_WATCHING, faceKindOf(d))
        }
        val t = r.days.last()
        assertFalse(t.notWatching)
        assertEquals(FaceKind.ALIVE, faceKindOf(t))
        assertFalse(t.decided)
    }

    @Test fun todayWithNoRowIsNotNotWatching() {
        val t = rec().days.last()
        assertTrue(t.watched)
        assertFalse(t.notWatching)
        assertFalse(t.decided)
    }

    @Test fun averageIgnoresNotWatching() {
        // week 28 Oct..3 Nov; 1 Nov is not watching, the other six have 28 reels
        val rows = listOf("2026-10-28", "2026-10-29", "2026-10-30", "2026-10-31", "2026-11-02", "2026-11-03")
            .map { row(it, 28) }
        val r = rec(rows, firstDay = "2026-10-28", limit = { 100 })
        assertTrue(r.day("2026-11-01").notWatching)
        assertEquals(168, r.weekTotal)
        assertEquals(28, r.weekAverage)
    }

    @Test fun emptyRecord() {
        val r = rec(firstDay = null)
        assertEquals(28, r.days.size)
        assertEquals(27, r.days.count { !it.tracked })
        assertEquals(today, r.days.last().date)
        assertEquals("Today is day one", survivedLine(r))
        assertEquals("0 days", daysLabel(r.longestSurvival))
        assertEquals("None yet", offenderLabel(r))
        assertEquals("No reels this week.", weekLine(r, Locale.UK))
        assertEquals(0, r.weekAverage)
        assertNull(r.worst)
        assertNull(r.offender)
        assertNull(notWatchingLegend(r))
    }

    @Test fun newDayShiftsTheGrid() {
        val rows = listOf(row("2026-11-03", 12))
        val r = rec(rows, on = LocalDate.of(2026, 11, 4))
        val last = r.days.last()
        assertEquals(LocalDate.of(2026, 11, 4), last.date)
        assertEquals(0, last.count)
        assertTrue(r.day("2026-11-03").decided)
        assertEquals(LocalDate.of(2026, 10, 8), r.days.first().date)
    }

    @Test fun copy() {
        val nineteen = Record(
            days = (0 until 28).map {
                val survivedDay = it < 19
                RecordDay(today.minusDays(27L - it), if (survivedDay) 1 else 40, 30, true, false, true)
            },
            perApp = emptyList(),
            todayLimit = 30,
        )
        assertEquals("Survived 19 of 28 days", survivedLine(nineteen))
        val one = rec(rows = listOf(row("2026-11-02", 5)), firstDay = "2026-11-02")
        assertEquals("Survived 1 of 1 day", survivedLine(one))
        assertEquals("1 day", daysLabel(1))
        assertEquals("2 days", daysLabel(2))

        // 169 over seven watched days, worst Sunday 45
        val counts = listOf(20, 20, 20, 20, 45, 24, 20) // 28 Oct .. 3 Nov
        assertEquals(169, counts.sum())
        val rows = counts.mapIndexed { i, c -> row(today.minusDays(6L - i).toString(), c, if (i % 2 == 0) ig else yt) }
        val w = rec(rows, firstDay = "2026-10-28", limit = { 100 })
        assertEquals("24 a day on average · worst Sun, 45", weekLine(w, Locale.UK))
        val todayWorst = rec(listOf(row("2026-11-03", 60), row("2026-11-02", 10)), firstDay = "2026-10-28", limit = { 100 })
        assertTrue(weekLine(todayWorst, Locale.UK).endsWith("worst today, 60"))

        assertEquals("Instagram", offenderLabel(w))
        val tie = rec(listOf(row("2026-11-02", 5, yt), row("2026-11-02", 5, ig)))
        assertEquals("Instagram", offenderLabel(tie))
        assertEquals(listOf(ig, yt), tie.perApp.map { it.packageName })

        assertEquals("Instagram Reels", feedLabel("com.instagram.android"))
        assertEquals("YouTube Shorts", feedLabel("com.google.android.youtube"))
        assertEquals("Tiktok", feedLabel("com.zhiliaoapp.musically.tiktok"))
    }

    @Test fun dayDescriptions() {
        val r = rec(
            rows = listOf(row("2026-11-01", 45), row("2026-11-02", 12), row("2026-11-03", 18), row("2026-10-30", 1)),
            watch = setOf("2026-10-31"),
            firstDay = "2026-10-08",
        )
        fun d(iso: String) = dayDescription(r.day(iso), Locale.UK)
        assertEquals("Sun 1 Nov, 45 reels, didn't make it", d("2026-11-01"))
        assertEquals("Mon 2 Nov, 12 reels, survived", d("2026-11-02"))
        assertEquals("Today, 18 reels so far", d("2026-11-03"))
        assertEquals("Fri 30 Oct, 1 reel, survived", d("2026-10-30"))
        assertEquals("Sat 31 Oct, 0 reels, survived", d("2026-10-31"))
        val fresh = rec(firstDay = "2026-10-08")
        assertEquals("Wed 7 Oct, not tracked yet", dayDescription(fresh.day("2026-10-07"), Locale.UK))
        assertEquals("Mon 2 Nov, not watching", dayDescription(fresh.day("2026-11-02"), Locale.UK))
        assertEquals("Greyed days: not watching", notWatchingLegend(fresh))
    }

    @Test fun countBadges() {
        val r = rec(
            rows = listOf(row("2026-10-30", 45), row("2026-10-31", 12), row("2026-11-03", 7)),
            watch = setOf("2026-11-02"),
            firstDay = "2026-10-20",
        )
        fun b(iso: String) = countBadgeOf(r.day(iso))
        assertEquals(CountBadge.NONE, b("2026-10-10")) // before tracking began
        assertEquals(CountBadge.NONE, b("2026-11-01")) // not watching
        assertEquals(CountBadge.OVER, b("2026-10-30"))
        assertEquals(CountBadge.PLAIN, b("2026-10-31"))
        assertEquals(CountBadge.PLAIN, b("2026-11-02")) // watched, no reels: a 0
        assertEquals(CountBadge.TODAY, b("2026-11-03"))
        val lost = rec(listOf(row("2026-11-03", 30)))
        assertEquals(CountBadge.OVER, countBadgeOf(lost.days.last()))
    }

    @Test fun futureRowsIgnored() {
        val base = rec(listOf(row("2026-11-02", 12)), watch = setOf("2026-11-01"))
        val with = rec(
            listOf(row("2026-11-02", 12), row("2026-11-05", 99)),
            watch = setOf("2026-11-01", "2026-11-05"),
        )
        assertEquals(base, with)
        val futureFirst = rec(listOf(row("2026-11-02", 12)), firstDay = "2026-10-07")
        assertEquals(28, futureFirst.days.size)
    }
}
