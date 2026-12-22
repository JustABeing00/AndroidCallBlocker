package com.yash.caller

import android.app.Application
import com.yash.caller.di.AppContainer
import com.yash.caller.screening.CallLogCleanupScheduler

class CallerApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Keep the periodic blocked-call cleanup registered whenever call-log access is held.
        if (container.callLogCleaner.hasPermission()) {
            CallLogCleanupScheduler.schedule(this)
        }
    }
}
