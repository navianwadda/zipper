package com.livetvpro.app.ui.webview

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.livetvpro.app.R

class TimerService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var durationSeconds = 0L
    private var startTimeMs = 0L
    private var remainingSeconds = 0L
    private var isPaused = false
    private var stopped = false

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (isPaused || stopped) return
            val elapsed = (System.currentTimeMillis() - startTimeMs) / 1000L
            remainingSeconds = durationSeconds - elapsed
            if (remainingSeconds <= 0) {
                if (!stopped) {
                    stopped = true
                    updateNotification(0)
                    try { sendBroadcast(Intent(ACTION_TIMER_DONE).setPackage(packageName)) } catch (_: Exception) {}
                    stopSelf()
                }
            } else {
                updateNotification(remainingSeconds)
                handler.postDelayed(this, 1000L)
            }
        }
    }

    companion object {
        const val ACTION_TIMER_DONE   = "com.livetvpro.app.AD_TIMER_DONE"
        const val EXTRA_DURATION      = "extra_duration"
        private const val ACTION_PAUSE  = "com.livetvpro.app.AD_TIMER_PAUSE"
        private const val ACTION_RESUME = "com.livetvpro.app.AD_TIMER_RESUME"
        private const val ACTION_STOP   = "com.livetvpro.app.AD_TIMER_STOP"
        private const val CHANNEL_ID  = "ad_timer_channel"
        private const val NOTIF_ID    = 9001

        @Volatile private var running = false

        fun start(context: Context, durationSeconds: Long) {
            val intent = Intent(context, TimerService::class.java)
                .putExtra(EXTRA_DURATION, durationSeconds)
            try {
                running = true
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {
                running = false
            }
        }

        fun pause(context: Context) {
            if (!running) return
            send(context, ACTION_PAUSE)
        }

        fun resume(context: Context) {
            if (!running) return
            send(context, ACTION_RESUME)
        }

        fun stop(context: Context) {
            if (!running) return
            running = false
            if (!send(context, ACTION_STOP)) {
                try { context.stopService(Intent(context, TimerService::class.java)) } catch (_: Exception) {}
            }
        }

        private fun send(context: Context, action: String): Boolean {
            val intent = Intent(context, TimerService::class.java).setAction(action)
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        createNotificationChannel()
    }

    private fun enterForeground(text: String): Boolean {
        return try {
            val notification = buildNotification(text)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(this, NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            } else {
                startForeground(NOTIF_ID, notification)
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (!enterForeground(if (action == ACTION_PAUSE) "Timer paused" else "Starting…")) {
            running = false
            stopped = true
            stopSelf()
            return START_NOT_STICKY
        }
        when (action) {
            ACTION_STOP -> {
                stopped = true
                handler.removeCallbacks(tickRunnable)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                if (!isPaused && !stopped) {
                    isPaused = true
                    handler.removeCallbacks(tickRunnable)
                    val elapsed = (System.currentTimeMillis() - startTimeMs) / 1000L
                    remainingSeconds = maxOf(0L, durationSeconds - elapsed)
                }
                updateNotification(remainingSeconds, paused = true)
            }
            ACTION_RESUME -> {
                if (isPaused && !stopped) {
                    isPaused = false
                    durationSeconds = remainingSeconds
                    startTimeMs = System.currentTimeMillis()
                    handler.post(tickRunnable)
                } else {
                    updateNotification(remainingSeconds)
                }
            }
            else -> {
                durationSeconds = intent?.getLongExtra(EXTRA_DURATION, 30L) ?: 30L
                remainingSeconds = durationSeconds
                startTimeMs = System.currentTimeMillis()
                isPaused = false
                stopped = false
                handler.removeCallbacks(tickRunnable)
                handler.post(tickRunnable)
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopped = true
        running = false
        handler.removeCallbacks(tickRunnable)
        try { stopForeground(STOP_FOREGROUND_REMOVE) } catch (_: Exception) {}
        super.onDestroy()
    }

    private fun updateNotification(remaining: Long, paused: Boolean = false) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val text = when {
            paused          -> "Timer paused (${remaining}s remaining)"
            remaining > 0   -> "Please wait ${remaining}s…"
            else            -> "Thank you for your support!"
        }
        try {
            getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification(text))
        } catch (_: Exception) {}
    }

    private fun buildNotification(text: String): Notification {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            ?: Intent()
        val tapIntent = PendingIntent.getActivity(
            this, 0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_play)
            .setContentTitle("Ad Timer")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(tapIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Ad Timer",
            NotificationManager.IMPORTANCE_LOW
        ).apply { description = "Counts down the ad timer" }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }
}
