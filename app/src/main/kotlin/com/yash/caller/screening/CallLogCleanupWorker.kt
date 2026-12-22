package com.yash.caller.screening

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.yash.caller.CallerApp
import java.util.concurrent.TimeUnit

/**
 * Periodic background sweep that deletes every `BLOCKED_TYPE` row from the system call log,
 * whoever blocked the call — Caller, the Phone app's built-in unknown-number/spam blocking, or
 * another call blocker. Android's minimum periodic interval is 15 minutes; WorkManager batches
 * the job with other system work and reschedules it after reboots. A no-op when call-log access
 * is not granted.
 */
class CallLogCleanupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? CallerApp ?: return Result.success()
        val cleaner = app.container.callLogCleaner
        if (!cleaner.hasPermission()) return Result.success()
        val deleted = runCatching { cleaner.eraseAllBlocked() }.getOrDefault(0)
        Log.i(TAG, "Periodic call-log cleanup deleted $deleted blocked row(s)")
        return Result.success()
    }

    private companion object {
        const val TAG = "CallerCleanup"
    }
}

/** Schedules the always-on periodic blocked-call cleanup. Safe to call repeatedly. */
object CallLogCleanupScheduler {

    const val UNIQUE_WORK_NAME = "caller_blocked_call_log_cleanup"

    /** Android's minimum interval for periodic work. */
    const val INTERVAL_MINUTES = 15L

    fun schedule(context: Context) {
        val appContext = context.applicationContext
        val request = PeriodicWorkRequestBuilder<CallLogCleanupWorker>(
            INTERVAL_MINUTES,
            TimeUnit.MINUTES,
        ).build()
        runCatching {
            WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }.onFailure { Log.w("CallerCleanup", "Could not schedule call-log cleanup", it) }
    }
}
