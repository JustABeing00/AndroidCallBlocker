package com.yash.caller.ui.format

import com.yash.caller.core.model.BlockedCall
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Date header label for a group of blocked calls. */
sealed interface DayLabel {
    data object Today : DayLabel
    data object Yesterday : DayLabel
    data class Date(val text: String) : DayLabel
}

data class BlockedCallDay(
    val date: LocalDate,
    val label: DayLabel,
    val calls: List<BlockedCall>,
)

/**
 * Groups blocked calls by calendar day, newest day first, newest call first inside each day.
 * Pure and deterministic (injectable [today] and [zone]) so it can be unit tested.
 */
fun groupBlockedCallsByDay(
    calls: List<BlockedCall>,
    today: LocalDate = LocalDate.now(),
    zone: ZoneId = ZoneId.systemDefault(),
): List<BlockedCallDay> {
    val grouped = LinkedHashMap<LocalDate, MutableList<BlockedCall>>()
    for (call in calls.sortedByDescending { it.timestamp }) {
        val date = Instant.ofEpochMilli(call.timestamp).atZone(zone).toLocalDate()
        grouped.getOrPut(date) { mutableListOf() }.add(call)
    }
    return grouped.map { (date, items) -> BlockedCallDay(date, dayLabel(date, today), items) }
}

fun dayLabel(date: LocalDate, today: LocalDate): DayLabel = when (date) {
    today -> DayLabel.Today
    today.minusDays(1) -> DayLabel.Yesterday
    else -> DayLabel.Date(formatFullDate(date, today))
}

internal fun formatFullDate(date: LocalDate, today: LocalDate): String =
    if (date.year == today.year) {
        date.format(DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH))
    } else {
        date.format(DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH))
    }

fun formatTime(timestamp: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    Instant.ofEpochMilli(timestamp).atZone(zone).format(DateTimeFormatter.ofPattern("h:mm a", Locale.US))

/** Compact timestamp for dashboard rows: time today, "Yesterday", or a short date. */
fun formatCompactTimestamp(
    timestamp: Long,
    now: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val date = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return when (date) {
        today -> formatTime(timestamp, zone)
        today.minusDays(1) -> "Yesterday"
        else -> if (date.year == today.year) {
            date.format(DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH))
        } else {
            date.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH))
        }
    }
}
