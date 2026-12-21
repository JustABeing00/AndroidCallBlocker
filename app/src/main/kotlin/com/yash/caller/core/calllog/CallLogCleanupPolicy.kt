package com.yash.caller.core.calllog

/**
 * Pure selection logic for erasing the call-log row Android writes when Caller rejects a call.
 *
 * Android's [android.telecom.CallScreeningService.CallResponse.Builder.setSkipCallLog] is
 * ignored for user-chosen screening apps: Telecom's `CallScreeningServiceFilter` forces
 * `shouldAddToCallLog = shouldAddToCallLog || packageTypeShouldAdd(packageType)`, where
 * `packageTypeShouldAdd` is true for every package except the carrier's (verified in AOSP
 * Android 11 through 15). A rejected call is therefore always written to the system call log
 * as `BLOCKED_TYPE` with `BLOCK_REASON_CALL_SCREENING_SERVICE`, and the only way to keep it
 * out of the dialer is to delete exactly that row afterwards.
 *
 * The row is located by its type, block reason and timestamp window around the call's
 * creation time — never by phone number, so private callers and differing number formats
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
     * Allow a generous window around it; only `BLOCKED_TYPE` rows with the call-screening
     * block reason are ever touched.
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
     * Selection for the single blocked call logged at [callTimestamp].
     *
     * [blockedType] and [screeningBlockReason] are passed in by the Android layer
     * (`CallLog.Calls.BLOCKED_TYPE` = 6, `BLOCK_REASON_CALL_SCREENING_SERVICE` = 1) so this
     * object stays pure Kotlin and JVM-testable.
     */
    fun queryFor(callTimestamp: Long, blockedType: Int, screeningBlockReason: Int): Query = Query(
        selection = "$COLUMN_TYPE = ? AND $COLUMN_BLOCK_REASON = ? AND $COLUMN_DATE BETWEEN ? AND ?",
        selectionArgs = arrayOf(
            blockedType.toString(),
            screeningBlockReason.toString(),
            (callTimestamp - WINDOW_BEFORE_MS).toString(),
            (callTimestamp + WINDOW_AFTER_MS).toString(),
        ),
    )

    /**
     * Selection for every call-screening blocked row, regardless of time. Used to clear
     * entries that were written before cleanup existed (older Caller versions, or a rejection
     * during which the app process was killed).
     */
    fun queryAllScreeningBlocked(blockedType: Int, screeningBlockReason: Int): Query = Query(
        selection = "$COLUMN_TYPE = ? AND $COLUMN_BLOCK_REASON = ?",
        selectionArgs = arrayOf(blockedType.toString(), screeningBlockReason.toString()),
    )

    private const val COLUMN_TYPE = "type"
    private const val COLUMN_BLOCK_REASON = "block_reason"
    private const val COLUMN_DATE = "date"
}
