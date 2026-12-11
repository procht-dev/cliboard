package com.cliboard.app

import android.app.Application
import com.cliboard.app.core.AppContainer

class CliboardApplication : Application() {

    lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        appContainer = AppContainer(this)
        appContainer.attachFileProviderTtlGate()
        appContainer.purgeScheduler.ensurePeriodicSweepScheduled()
    }
}
