package com.yash.caller.ui

import com.yash.caller.core.model.BlockReason
import com.yash.caller.core.model.BlockedCall
import com.yash.caller.ui.format.DayLabel
import com.yash.caller.ui.format.formatCompactTimestamp
import com.yash.caller.ui.format.groupBlockedCallsByDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class CallFormattingTest {

    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 12, 20)

    private fun ts(date: LocalDate, hour: Int, minute: Int): Long =
        LocalDateTime.of(date, LocalTime.of(hour, minute)).atZone(zone).toInstant().toEpochMilli()

    private fun call(id: Long, timestamp: Long) =
        BlockedCall(id, timestamp, "9876543210", BlockReason.NOT_IN_CONTACTS)

    @Test
    fun groupsByDay_newestFirst_withTodayYesterdayAndDateLabels() {
        val calls = listOf(
            call(1, ts(today.minusDays(2), 9, 0)),
            call(2, ts(today, 14, 5)),
            call(3, ts(today.minusDays(1), 22, 30)),
            call(4, ts(today, 8, 15)),
            call(5, ts(today.minusYears(1), 10, 0)),
        )
        val groups = groupBlockedCallsByDay(calls, today, zone)

        assertEquals(4, groups.size)
        assertEquals(DayLabel.Today, groups[0].label)
        assertEquals(listOf(2L, 4L), groups[0].calls.map { it.id })
        assertEquals(DayLabel.Yesterday, groups[1].label)
        assertEquals(listOf(3L), groups[1].calls.map { it.id })
        assertEquals("December 18", (groups[2].label as DayLabel.Date).text)
        assertEquals("December 20, 2025", (groups[3].label as DayLabel.Date).text)
    }

    @Test
    fun emptyInput_producesNoGroups() {
        assertTrue(groupBlockedCallsByDay(emptyList(), today, zone).isEmpty())
    }

    @Test
    fun compactTimestamp_timeToday_yesterdayOrShortDate() {
        val now = ts(today, 18, 0)
        assertEquals("2:05 PM", formatCompactTimestamp(ts(today, 14, 5), now, zone))
        assertEquals("Yesterday", formatCompactTimestamp(ts(today.minusDays(1), 22, 30), now, zone))
        assertEquals("Dec 18", formatCompactTimestamp(ts(today.minusDays(2), 9, 0), now, zone))
        assertEquals("Dec 20, 2025", formatCompactTimestamp(ts(today.minusYears(1), 9, 0), now, zone))
    }

    @Test
    fun fullTime_usesTwelveHourClock() {
        assertEquals("2:05 PM", com.yash.caller.ui.format.formatTime(ts(today, 14, 5), zone))
        assertEquals("12:00 AM", com.yash.caller.ui.format.formatTime(ts(today, 0, 0), zone))
    }
}
