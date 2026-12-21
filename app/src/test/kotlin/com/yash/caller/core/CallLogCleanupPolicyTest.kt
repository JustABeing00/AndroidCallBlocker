package com.yash.caller.core

import com.yash.caller.core.calllog.CallLogCleanupPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CallLogCleanupPolicyTest {

    private val blockedType = 6
    private val screeningReason = 1

    @Test
    fun queryFor_targetsOnlyBlockedScreeningRowsInDateWindow() {
        val query = CallLogCleanupPolicy.queryFor(
            callTimestamp = 1_000_000L,
            blockedType = blockedType,
            screeningBlockReason = screeningReason,
        )
        assertEquals(
            "type = ? AND block_reason = ? AND date BETWEEN ? AND ?",
            query.selection,
        )
    }

    @Test
    fun queryFor_argsMatchWindowAroundCallTimestamp() {
        val timestamp = 1_797_240_000_000L
        val query = CallLogCleanupPolicy.queryFor(timestamp, blockedType, screeningReason)
        assertEquals(
            listOf(
                "6",
                "1",
                (timestamp - 30_000L).toString(),
                (timestamp + 10_000L).toString(),
            ),
            query.selectionArgs.toList(),
        )
    }

    @Test
    fun queryFor_windowBoundsAreInclusiveEdgesOfTimestamp() {
        val query = CallLogCleanupPolicy.queryFor(0L, blockedType, screeningReason)
        assertEquals(
            listOf("-30000", "10000"),
            query.selectionArgs.drop(2),
        )
        // A row at the exact edge of the window is still matched: BETWEEN is inclusive.
        val start = query.selectionArgs[2].toLong()
        val end = query.selectionArgs[3].toLong()
        assertTrue(start == -CallLogCleanupPolicy.WINDOW_BEFORE_MS)
        assertTrue(end == CallLogCleanupPolicy.WINDOW_AFTER_MS)
    }

    @Test
    fun queryAllScreeningBlocked_hasNoDateRestriction() {
        val query = CallLogCleanupPolicy.queryAllScreeningBlocked(blockedType, screeningReason)
        assertEquals("type = ? AND block_reason = ?", query.selection)
        assertEquals(listOf("6", "1"), query.selectionArgs.toList())
    }

    @Test
    fun queryEquality_comparesArgsByContent() {
        val a = CallLogCleanupPolicy.queryAllScreeningBlocked(blockedType, screeningReason)
        val b = CallLogCleanupPolicy.queryAllScreeningBlocked(blockedType, screeningReason)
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
