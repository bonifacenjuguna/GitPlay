package com.gitplay.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class StatsInsightsTest {
    private val today = LocalDate.of(2026, 12, 13)
    private fun day(back: Long, seconds: Long) = today.minusDays(back) to DayStats(seconds = seconds)

    @Test fun quietTodayKeepsTheStreak() {
        val s = streaks(listOf(day(3, 0), day(2, 5), day(1, 5), day(0, 0)))
        assertEquals(Streak(2, 2), s)
    }

    @Test fun changeNeedsSomethingToCompare() {
        assertNull(percentChange(10, null))
        assertNull(percentChange(10, 0))
        assertEquals(-50, percentChange(5, 10))
    }

    @Test fun quotaWarnsOnlyWhenItRunsOutBeforeReset() {
        // Half an hour in, 4000 of 5000 used: the other 1000 last 450 seconds.
        assertEquals(450L, quotaRunsOutIn(5000, 1000, 1800, 0))
        assertNull(quotaRunsOutIn(5000, 4000, 1800, 0))
    }

    @Test fun longRangesAreGroupedByWeek() {
        val buckets = chartBuckets((89L downTo 0L).map { day(it, 1) })
        assertEquals(13, buckets.size)
        assertEquals(90L, buckets.sumOf { it.second })
    }
}
