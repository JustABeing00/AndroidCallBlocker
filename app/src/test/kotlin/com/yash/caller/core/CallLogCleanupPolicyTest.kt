package com.yash.caller.core

import com.yash.caller.core.calllog.CallLogCleanupPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallLogCleanupPolicyTest {

    private val blockedType = 6

    @Test
    fun queryFor_targetsOnlyBlockedRowsInDateWindow() {
        val query = CallLogCleanupPolicy.queryFor(
            callTimestamp = 1_000_000L,
            blockedType = blockedType,
        )
        assertEquals(
            "type = ? AND date BETWEEN ? AND ?",
            query.selection,
        )
        // No block_reason condition: rows written by any blocker in the window are erased.
        assertFalse(query.selection.contains("block_reason"))
    }

    @Test
    fun queryFor_argsMatchWindowAroundCallTimestamp() {
        val timestamp = 1_797_240_000_000L
        val query = CallLogCleanupPolicy.queryFor(timestamp, blockedType)
        assertEquals(
            listOf(
                "6",
                (timestamp - 30_000L).toString(),
                (timestamp + 10_000L).toString(),
            ),
            query.selectionArgs.toList(),
        )
    }

    @Test
    fun queryFor_windowBoundsAreInclusiveEdgesOfTimestamp() {
        val query = CallLogCleanupPolicy.queryFor(0L, blockedType)
        assertEquals(
            listOf("-30000", "10000"),
            query.selectionArgs.drop(1),
        )
        // A row at the exact edge of the window is still matched: BETWEEN is inclusive.
        val start = query.selectionArgs[1].toLong()
        val end = query.selectionArgs[2].toLong()
        assertTrue(start == -CallLogCleanupPolicy.WINDOW_BEFORE_MS)
        assertTrue(end == CallLogCleanupPolicy.WINDOW_AFTER_MS)
    }

    @Test
    fun queryAllBlocked_deletesEveryBlockedRowRegardlessOfBlockerOrDate() {
        val query = CallLogCleanupPolicy.queryAllBlocked(blockedType)
        assertEquals("type = ?", query.selection)
        assertEquals(listOf("6"), query.selectionArgs.toList())
        // Every block reason matches: call screening, blocked number, unknown/private number, …
        assertFalse(query.selection.contains("block_reason"))
        assertFalse(query.selection.contains("date"))
    }

    @Test
    fun queryEquality_comparesArgsByContent() {
        val a = CallLogCleanupPolicy.queryAllBlocked(blockedType)
        val b = CallLogCleanupPolicy.queryAllBlocked(blockedType)
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
    }

    @Test
    fun retryDelays_arePositiveAndBoundedWithinTenSeconds() {
        val delays = CallLogCleanupPolicy.RETRY_DELAYS_MS
        assertTrue(delays.isNotEmpty())
        assertTrue(delays.all { it > 0 })
        assertTrue(delays.toList() == delays.sorted())
        assertTrue(delays.sum() <= 10_000L)
    }
}
