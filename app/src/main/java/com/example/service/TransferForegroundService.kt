package com.example.service

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.R

/**
 * Short-lived foreground service used ONLY for active user-initiated transfers (ZIP upload,
 * backup download, server import). Never runs permanently; implements Android 15 onTimeout()
 * gracefully so the 6-hour dataSync limit never crashes the app.
 */
class TransferForegroundService : Service() {

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_STOP
        if (action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
            return START_NOT_STICKY
        }
        val title = intent?.getStringExtra(EXTRA_TITLE) ?: "MoonHost Transfer"
        val detail = intent?.getStringExtra(EXTRA_DETAIL) ?: "Transferring files over SSH..."
        val notification = buildNotification(title, detail)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Android 15 (API 35+) dataSync 6-hour quota reached — shut down cleanly.
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(title: String, detail: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(detail)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

    companion object {
        private const val CHANNEL_ID = "moonhost_transfers"
        private const val NOTIFICATION_ID = 4201
        private const val ACTION_START = "com.moonstudio.moonhost.START_TRANSFER"
        private const val ACTION_STOP = "com.moonstudio.moonhost.STOP_TRANSFER"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_DETAIL = "extra_detail"

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(NotificationManager::class.java) ?: return
                if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        "MoonHost Transfers",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Shows progress for active server imports, uploads, and backup downloads."
                    }
                    nm.createNotificationChannel(channel)
                }
            }
        }

        fun startSafely(context: Context, title: String, detail: String): Boolean {
            return try {
                val intent = Intent(context, TransferForegroundService::class.java).apply {
                    action = ACTION_START
                    putExtra(EXTRA_TITLE, title)
                    putExtra(EXTRA_DETAIL, detail)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                true
            } catch (_: ForegroundServiceStartNotAllowedException) {
                false
            } catch (_: Exception) {
                false
            }
        }

        fun stopSafely(context: Context) {
            runCatching {
                context.startService(
                    Intent(context, TransferForegroundService::class.java).apply {
                        action = ACTION_STOP
                    }
                )
            }
        }
    }
}

/**
 * Opportunistic WorkManager helper — NEVER promised as exact scheduling.
 * Exact scheduling and missed-job catch-up run inside Termux via moonhost_scheduler.sh.
 */
class BackupCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        // Lightweight opportunistic marker; authoritative backup execution happens inside Termux.
        return Result.success()
    }
}
