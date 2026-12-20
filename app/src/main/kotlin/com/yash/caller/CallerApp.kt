package com.yash.caller

import android.app.Application
import com.yash.caller.di.AppContainer

class CallerApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
