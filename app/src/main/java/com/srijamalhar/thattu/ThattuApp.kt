package com.srijamalhar.thattu

import android.app.Application
import com.srijamalhar.thattu.di.AppContainer
import com.srijamalhar.thattu.work.ReraReminders

class ThattuApp : Application() {
    /** Hand-wired dependencies: small enough that a DI framework would only add build time. */
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        ReraReminders.createChannel(this)
    }
}
