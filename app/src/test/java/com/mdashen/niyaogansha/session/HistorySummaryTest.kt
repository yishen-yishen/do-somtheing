package com.mdashen.niyaogansha.session

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HistorySummaryTest {
    private val zone = ZoneId.of("Asia/Shanghai")

    @Test fun groupsByLocalCalendarIncludingWeekAcrossNewYear() {
        val entries = sequenceOf(
            entry("2025-12-31T15:59:00Z", "阅读", 1000),
            entry("2025-12-31T16:00:00Z", "阅读", 2000)
        )
        assertEquals(listOf("2026-01-01", "2025-12-31"), dates(entries, HistoryPeriod.DAY))
        assertEquals(listOf("2025-12-29"), dates(entries, HistoryPeriod.WEEK))
        for (period in listOf(HistoryPeriod.MONTH, HistoryPeriod.QUARTER, HistoryPeriod.YEAR)) {
            assertEquals(2, dates(entries, period).size)
        }
        assertEquals(LocalDate.parse("2026-10-01"), HistoryPeriod.QUARTER.start(LocalDate.parse("2026-12-21")))
    }

    @Test fun combinesPurposesAndExcludesBlankRecordsWhenRequested() {
        val at = "2026-11-30T01:00:00Z"
        val entries = sequenceOf(
            entry(at, " 阅读 ", 1200),
            entry(at, "阅读", 2300, estimated = true),
            entry(at, null, 0),
            entry(at, "  ", 0),
            entry(at, "未填写目的", 1000)
        )
        val totals = summarizeHistory(entries, HistoryPeriod.MONTH, false, zone).single().purposes
        assertEquals(PurposeTotal("阅读", count = 2, usedMs = 3500, estimated = true), totals.first())
        assertEquals(2, totals.single { it.purpose == null }.count)
        assertEquals(listOf("阅读", "未填写目的"),
            summarizeHistory(entries, HistoryPeriod.MONTH, true, zone).single().purposes.map { it.purpose })
        assertTrue(summarizeHistory(sequenceOf(entry(at, null, 0)), HistoryPeriod.DAY, true, zone).isEmpty())
    }

    private fun dates(entries: Sequence<HistorySummaryEntry>, period: HistoryPeriod) =
        summarizeHistory(entries, period, false, zone).map { it.start.toString() }

    private fun entry(at: String, purpose: String?, used: Long, estimated: Boolean = false) =
        HistorySummaryEntry(Instant.parse(at).toEpochMilli(), purpose, used, estimated)
}
