package com.nvllz.stepsy

import android.app.Application
import com.nvllz.stepsy.util.AppPreferences
import com.nvllz.stepsy.util.NotificationChannels
import com.nvllz.stepsy.util.Util

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        AppPreferences.init(applicationContext)
        Util.init(applicationContext)
        Util.refreshDayStartCache()
        com.nvllz.stepsy.fork.day.DayClock.init(this) // fork: day ends when you sleep
        NotificationChannels.ensureAll(this)
    }
}