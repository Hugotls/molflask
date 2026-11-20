package com.hugoapps.labbench

import android.app.Application

class LabBenchApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notificationManager.ensureChannels()
        container.timerCoordinator.restoreAllTimers()
    }
}
