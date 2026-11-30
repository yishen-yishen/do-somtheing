package com.mdashen.niyaogansha.session

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

internal enum class HistoryPeriod(val label: String) {
    DAY("按天"), WEEK("按周"), MONTH("按月"), QUARTER("按季度"), YEAR("按年");

    fun start(date: LocalDate): LocalDate = when (this) {
        DAY -> date
        WEEK -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        MONTH -> date.withDayOfMonth(1)
        QUARTER -> LocalDate.of(date.year, (date.monthValue - 1) / 3 * 3 + 1, 1)
        YEAR -> date.withDayOfYear(1)
    }

    fun title(start: LocalDate): String = when (this) {
        DAY -> start.toString()
        WEEK -> "$start ～ ${start.plusDays(6)}"
        MONTH -> "${start.year} 年 ${start.monthValue} 月"
        QUARTER -> "${start.year} 年第 ${(start.monthValue - 1) / 3 + 1} 季度"
        YEAR -> "${start.year} 年"
    }
}

internal data class HistorySummaryEntry(
    val at: Long,
    val purpose: String?,
    val usedMs: Long,
    val estimated: Boolean
)

internal data class PurposeTotal(
    val purpose: String?,
    val count: Int = 0,
    val usedMs: Long = 0,
    val estimated: Boolean = false
)

internal data class HistoryBucket(val start: LocalDate, val purposes: List<PurposeTotal>)

internal fun summarizeHistory(
    entries: Sequence<HistorySummaryEntry>,
    period: HistoryPeriod,
    excludeBlank: Boolean,
    zone: ZoneId
): List<HistoryBucket> {
    val buckets = mutableMapOf<LocalDate, MutableMap<String?, PurposeTotal>>()
    for (entry in entries) {
        val purpose = entry.purpose?.trim()?.takeIf(String::isNotEmpty)
        if (excludeBlank && purpose == null) continue
        val date = Instant.ofEpochMilli(entry.at).atZone(zone).toLocalDate()
        val totals = buckets.getOrPut(period.start(date)) { mutableMapOf() }
        val previous = totals[purpose] ?: PurposeTotal(purpose)
        totals[purpose] = previous.copy(
            count = previous.count + 1,
            usedMs = previous.usedMs + entry.usedMs.coerceAtLeast(0),
            estimated = previous.estimated || entry.estimated
        )
    }
    return buckets.entries.sortedByDescending { it.key }.map { (date, totals) ->
        HistoryBucket(date, totals.values.sortedWith(
            compareByDescending<PurposeTotal> { it.usedMs }.thenByDescending { it.count }.thenBy { it.purpose }
        ))
    }
}
