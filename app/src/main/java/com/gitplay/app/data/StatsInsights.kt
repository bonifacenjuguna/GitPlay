package com.gitplay.app.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** The sums behind the Statistics screen. Pure, so they can be tested without a phone. */

/** [days] is null for "everything there is". */
enum class StatsRange(val label: String, val days: Int?) {
    TODAY("Today", 1), WEEK("7 days", 7), MONTH("30 days", 30), QUARTER("90 days", 90), ALL("All", null)
}

private const val KEPT_DAYS = 400

fun StatsSnapshot.firstDay(zone: ZoneId = ZoneId.systemDefault()): LocalDate =
    java.time.Instant.ofEpochMilli(firstUse).atZone(zone).toLocalDate()

/** Every day in [range], oldest first, with empty days filled in. */
fun StatsSnapshot.daysIn(range: StatsRange, today: LocalDate = LocalDate.now()): List<Pair<LocalDate, DayStats>> {
    val count = range.days ?: run {
        // Older versions may have saved days from before the counting date, so look at both.
        val oldest = (days.keys + firstDay()).minByOrNull { it.toEpochDay() } ?: today
        (ChronoUnit.DAYS.between(oldest, today).toInt() + 1).coerceIn(1, KEPT_DAYS)
    }
    return (count - 1 downTo 0).map { back -> today.minusDays(back.toLong()).let { it to (days[it] ?: DayStats()) } }
}

/** The same length of time just before [range], or null when counting had not started by then. */
fun StatsSnapshot.previous(range: StatsRange, today: LocalDate = LocalDate.now()): DayStats? {
    val n = range.days ?: return null
    val start = today.minusDays(2L * n - 1)
    if (firstDay().isAfter(start)) return null
    return (0 until n).map { days[start.plusDays(it.toLong())] ?: DayStats() }.total()
}

/** Whole percent up or down; null when there is nothing to compare with. */
fun percentChange(now: Long, before: Long?): Int? =
    if (before == null || before <= 0L) null else ((now - before) * 100 / before).toInt()

/** The weekday with the most time per day on average. */
fun busiestWeekday(days: List<Pair<LocalDate, DayStats>>): Pair<DayOfWeek, Long>? =
    days.groupBy({ it.first.dayOfWeek }, { it.second.seconds })
        .map { (day, seconds) -> day to seconds.sum() / seconds.size }
        .filter { it.second > 0 }
        .maxByOrNull { it.second }

fun peakHour(byHour: Map<String, Int>): Int? = byHour.entries.filter { it.value > 0 }.maxByOrNull { it.value }?.key?.toIntOrNull()

data class Streak(val current: Int, val longest: Int)

/** [days] oldest first. A quiet today does not break the current streak until the day is over. */
fun streaks(days: List<Pair<LocalDate, DayStats>>): Streak {
    var run = 0
    var longest = 0
    days.forEach { (_, d) -> run = if (d.active) run + 1 else 0; longest = maxOf(longest, run) }
    val backwards = days.asReversed()
    val current = backwards.drop(if (backwards.firstOrNull()?.second?.active == true) 0 else 1).takeWhile { it.second.active }.size
    return Streak(current, longest)
}

/** Seconds until the quota runs out at this hour's pace, only if that happens before it refills. */
fun quotaRunsOutIn(limit: Int, remaining: Int, resetEpochSec: Long, nowEpochSec: Long): Long? {
    val used = limit - remaining
    val left = resetEpochSec - nowEpochSec
    val elapsed = 3600 - left
    // The first few minutes of a window are too little to judge a pace by.
    if (used <= 0 || left <= 0 || elapsed < 300) return null
    val seconds = remaining.coerceAtLeast(0).toLong() * elapsed / used
    return seconds.takeIf { it < left }
}

/** Adds long ranges up by week, so a chart never has hundreds of bars. Each pair is (first day, seconds). */
fun chartBuckets(days: List<Pair<LocalDate, DayStats>>): List<Pair<LocalDate, Long>> {
    if (days.size <= 45) return days.map { it.first to it.second.seconds }
    return days.asReversed().chunked(7).map { week -> week.last().first to week.sumOf { it.second.seconds } }.asReversed()
}

fun statsCsv(days: List<Pair<LocalDate, DayStats>>): String = buildString {
    appendLine("date,seconds,visits,screens,changes,quota_requests,served_free,errors,bytes")
    days.forEach { (date, d) ->
        appendLine("$date,${d.seconds},${d.sessions},${d.views.values.sum()},${d.writes},${d.requests},${d.saved},${d.errors},${d.bytes}")
    }
}
