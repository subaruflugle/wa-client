package com.subaruflugle.wchat

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        Prefs.apply(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val messages = NotificationChannel(
                CH_MESSAGES,
                getString(R.string.notif_channel),
                NotificationManager.IMPORTANCE_HIGH
            )
            messages.description = getString(R.string.notif_channel_desc)
            nm.createNotificationChannel(messages)

            val service = NotificationChannel(
                CH_SERVICE,
                getString(R.string.notif_service),
                NotificationManager.IMPORTANCE_LOW
            )
            service.description = getString(R.string.notif_service_desc)
            nm.createNotificationChannel(service)
        }
    }

    companion object {
        const val CH_MESSAGES = "messages"
        const val CH_SERVICE = "service"

        lateinit var instance: App
            private set
    }
}
