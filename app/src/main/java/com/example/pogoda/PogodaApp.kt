package com.example.pogoda

import android.app.Application
import android.content.Context

class PogodaApp : Application() {
    override fun onCreate() {
        super.onCreate()

        WeatherNotifications.createChannel(this)

        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_NOTIFICATIONS_ENABLED, false)) {
            WeatherWorkScheduler.schedulePeriodic(this)
        }
    }
}