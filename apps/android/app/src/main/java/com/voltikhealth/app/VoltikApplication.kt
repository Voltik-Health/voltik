package com.voltikhealth.app

import android.app.Application
import com.voltikhealth.app.push.Notifications

class VoltikApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Notifications.createChannels(this)
    }
}
