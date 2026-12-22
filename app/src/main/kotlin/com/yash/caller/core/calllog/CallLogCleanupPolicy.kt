package com.yash.caller.core.calllog

/**
 * Pure selection logic for erasing blocked-call rows from the system call log.
 *
 * Android writes every call rejected by a screening app into the system call log as
 * `BLOCKED_TYPE` (the `setSkipCallLog` flag is ignored for user-chosen screening apps), and the
 * Phone app's built-in "block unknown numbers" / blocklist and other call blockers log their
 * blocked calls the same way — only the `block_reason` column differs (call-screening service,
 * blocked number, unknown number, private number, …).
 *
 * Caller erases *every* `BLOCKED_TYPE` row no matter who blocked the call, so no blocked caller
 * is ever left visible in the dialer. Rows are located by type (and a short time window right
 * after a rejection) — never by phone number, so private callers and differing number formats
 * are handled the same way.
 */
object CallLogCleanupPolicy {

    /**
     * Delay before each deletion attempt after a rejection. Telecom logs the blocked call
     * asynchronously (an AsyncTask), so the row may not exist yet when `respondToCall` returns;
     * retrying for a few seconds catches it without keeping the screening response waiting.
     */
    val RETRY_DELAYS_MS: LongArray = longArrayOf(200L, 500L, 1_000L, 2_000L, 4_000L)

    /**
     * The call-log row's `date` is the call's creation time (the same value Caller records).
     * Allow a generous window around it; only `BLOCKED_TYPE` rows are ever touched.
     */
    const val WINDOW_BEFORE_MS = 30_000L
    const val WINDOW_AFTER_MS = 10_000L

    /** A content-provider selection with its bind arguments. */
    data class Query(val selection: String, val selectionArgs: Array<String>) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Query) return false
            return selection == other.selection && selectionArgs.contentEquals(other.selectionArgs)
        }

        override fun hashCode(): Int = 31 * selection.hashCode() + selectionArgs.contentHashCode()
    }

    /**
     * Selection for blocked-call rows logged around [callTimestamp] (used right after Caller
     * rejects a call). Any block reason matches, so a row written by another blocker in the same
     * window is erased too.
     *
     * [blockedType] is passed in by the Android layer (`CallLog.Calls.BLOCKED_TYPE` = 6) so this
     * object stays pure Kotlin and JVM-testable.
     */
    fun queryFor(callTimestamp: Long, blockedType: Int): Query = Query(
        selection = "$COLUMN_TYPE = ? AND $COLUMN_DATE BETWEEN ? AND ?",
        selectionArgs = arrayOf(
            blockedType.toString(),
            (callTimestamp - WINDOW_BEFORE_MS).toString(),
            (callTimestamp + WINDOW_AFTER_MS).toString(),
        ),
    )

    /**
     * Selection for every blocked-call row, whoever blocked it and regardless of time. Used by
     * the background sweep (after each screened call, on app open, and the periodic worker).
     */
    fun queryAllBlocked(blockedType: Int): Query = Query(
        selection = "$COLUMN_TYPE = ?",
        selectionArgs = arrayOf(blockedType.toString()),
    )

    private const val COLUMN_TYPE = "type"
    private const val COLUMN_DATE = "date"
}
