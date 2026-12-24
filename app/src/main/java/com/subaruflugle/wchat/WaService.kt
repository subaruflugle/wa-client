package com.subaruflugle.wchat

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat

/**
 * Keeps the WhatsApp socket alive while the app is in the background.
 * Without a server this foreground service is the only thing that can.
 */
class WaService : Service() {

    @Volatile
    private var running = false
    private var worker: Thread? = null
    private var lastError: String = ""

    override fun onCreate() {
        super.onCreate()
        startForegroundCompat()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!running) {
            running = true
            worker = Thread { loop() }.also { it.start() }
        }
        return START_STICKY
    }

    private fun loop() {
        Wa.ensure(this) ?: return
        while (running) {
            val raw = try {
                Wa.pollEvent(20000)
            } catch (t: Throwable) {
                ""
            }
            if (!raw.isNullOrEmpty()) {
                try {
                    Wa.handle(raw, this)
                } catch (t: Throwable) {
                    lastError = t.message ?: "handle"
                }
            }
        }
    }

    private fun startForegroundCompat() {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        )
        val n: Notification = NotificationCompat.Builder(this, App.CH_SERVICE)
            .setSmallIcon(R.drawable.ic_chat)
            .setContentTitle(getString(R.string.notif_service))
            .setContentText(getString(R.string.notif_service_desc))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(open)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(1, n)
        }
    }

    override fun onDestroy() {
        running = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
