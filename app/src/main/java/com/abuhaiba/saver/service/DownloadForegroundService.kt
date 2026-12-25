package com.abuhaiba.saver.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.abuhaiba.saver.MainActivity

class DownloadForegroundService : Service() {

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_UPDATE -> {
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "ABU HAIBA SAVER"
                val detail = intent.getStringExtra(EXTRA_DETAIL) ?: "جاري التنزيل..."
                val progress = intent.getIntExtra(EXTRA_PROGRESS, 0)
                val count = intent.getIntExtra(EXTRA_COUNT, 1)
                val notification = buildNotification(this, title, detail, progress, count)
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(NOTIFICATION_ID, notification)
            }
            else -> {
                val title = intent?.getStringExtra(EXTRA_TITLE) ?: "ABU HAIBA SAVER"
                val count = intent?.getIntExtra(EXTRA_COUNT, 1) ?: 1
                val notification = buildNotification(
                    this,
                    title,
                    "جاري التحضير للتنزيل...",
                    0,
                    count
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "abu_haiba_downloads"
        private const val NOTIFICATION_ID = 4201
        private const val ACTION_START = "com.abuhaiba.saver.action.START"
        private const val ACTION_UPDATE = "com.abuhaiba.saver.action.UPDATE"
        private const val ACTION_STOP = "com.abuhaiba.saver.action.STOP"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_DETAIL = "extra_detail"
        private const val EXTRA_PROGRESS = "extra_progress"
        private const val EXTRA_COUNT = "extra_count"

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "تنزيلات ABU HAIBA SAVER",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "يعرض تقدم تنزيل الفيديو والصوت من وسائل التواصل الاجتماعي"
                    setShowBadge(false)
                }
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.createNotificationChannel(channel)
            }
        }

        fun start(context: Context, title: String, activeCount: Int) {
            ensureChannel(context)
            val intent = Intent(context, DownloadForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_COUNT, activeCount)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun updateNotification(
            context: Context,
            title: String,
            detail: String,
            progress: Int,
            activeCount: Int
        ) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(
                NOTIFICATION_ID,
                buildNotification(context, title, detail, progress, activeCount)
            )
        }

        fun stop(context: Context) {
            val intent = Intent(context, DownloadForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching {
                context.startService(intent)
            }
        }

        private fun buildNotification(
            context: Context,
            title: String,
            detail: String,
            progress: Int,
            activeCount: Int
        ): Notification {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val header = if (activeCount > 1) {
                "جاري تنزيل $activeCount ملفات"
            } else {
                "جاري التنزيل • ABU HAIBA SAVER"
            }
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(header)
                .setContentText("$title — $detail")
                .setProgress(100, progress.coerceIn(0, 100), progress <= 0)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(pendingIntent)
                .build()
        }
    }
}
