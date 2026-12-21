package com.appstudio.app

import android.app.Application

class AppStudioApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Auth.init(this)
        BuildNotifications.ensureChannel(this)
        CrashReporter.install(this)
    }
}
