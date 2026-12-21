package com.yash.caller.screening

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog
import androidx.core.content.ContextCompat
import com.yash.caller.core.calllog.CallLogCleanupPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Erases the BLOCKED_TYPE call-log row that Android writes when Caller rejects a call.
 *
 * Deployment note: `WRITE_CALL_LOG` is a hard-restricted permission on Android 11+. Installing
 * with `adb install` (or the system package installer, which whitelists restricted permissions
 * at install) makes it grantable; otherwise the runtime prompt is never offered.
 *
 * Deletion only — Caller never queries or reads the call log and never declares READ_CALL_LOG.
 */
class CallLogCleaner(context: Context) {

    private val appContext = context.applicationContext

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.WRITE_CALL_LOG) ==
            PackageManager.PERMISSION_GRANTED

    /** One-shot delete for the row created for the blocked call at [callTimestamp]. */
    fun eraseBlockedCall(callTimestamp: Long): Int = delete(
        CallLogCleanupPolicy.queryFor(
            callTimestamp = callTimestamp,
            blockedType = CallLog.Calls.BLOCKED_TYPE,
            screeningBlockReason = CallLog.Calls.BLOCK_REASON_CALL_SCREENING_SERVICE,
        ),
    )

    /** Removes every call-screening blocked entry still present in the dialer's call log. */
    suspend fun eraseAllScreeningBlocked(): Int = withContext(Dispatchers.IO) {
        delete(
            CallLogCleanupPolicy.queryAllScreeningBlocked(
                blockedType = CallLog.Calls.BLOCKED_TYPE,
                screeningBlockReason = CallLog.Calls.BLOCK_REASON_CALL_SCREENING_SERVICE,
            ),
        )
    }

    /**
     * Retries briefly after a rejection because Telecom inserts the BLOCKED_TYPE row
     * asynchronously. Stops as soon as a deletion succeeds. Runs on IO; never throws.
     */
    suspend fun eraseAfterRejection(callTimestamp: Long) {
        if (!hasPermission()) return
        for (delayMs in CallLogCleanupPolicy.RETRY_DELAYS_MS) {
            delay(delayMs)
            val deleted = withContext(Dispatchers.IO) { eraseBlockedCall(callTimestamp) }
            if (deleted > 0) return
        }
    }

    private fun delete(query: CallLogCleanupPolicy.Query): Int {
        if (!hasPermission()) return 0
        return runCatching {
            appContext.contentResolver.delete(
                CallLog.Calls.CONTENT_URI,
                query.selection,
                query.selectionArgs,
            )
        }.getOrDefault(0)
    }
}
