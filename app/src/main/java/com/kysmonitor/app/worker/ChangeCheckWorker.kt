package com.kysmonitor.app.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.kysmonitor.app.MainActivity
import com.kysmonitor.app.R
import com.kysmonitor.app.data.local.KysRepository
import java.util.concurrent.TimeUnit

class ChangeCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repo = KysRepository(applicationContext)
        if (!repo.prefs.notificationsEnabled || !repo.prefs.hasCredentials()) {
            return Result.success()
        }

        return try {
            val sync = repo.syncNow()
            if (sync.newChanges.isNotEmpty()) {
                val title = if (sync.newChanges.size == 1) {
                    "Başvuru Güncellendi: ${sync.newChanges.first().program.ifBlank { "KYS" }}"
                } else {
                    "KYS Monitor: ${sync.newChanges.size} yeni değişiklik"
                }
                val body = sync.newChanges.take(3).joinToString("\n") { ch ->
                    val firstDiff = ch.changes.firstOrNull()
                    val detail = if (firstDiff != null) {
                        "${firstDiff.label}: ${firstDiff.newValue.ifBlank { "(boş)" }}"
                    } else {
                        "Durum güncellendi"
                    }
                    "${ch.program}: $detail"
                }
                showNotification(applicationContext, title, body)
            }
            Result.success()
        } catch (exc: Exception) {
            repo.prefs.lastError = exc.message
            Result.retry()
        }
    }

    companion object {
        const val CHANNEL_ID = "kys_monitor_changes"
        private const val WORK_NAME = "kys_monitor_direct_periodic_check"
        private const val NOTIFICATION_ID = 4801

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "KYS Başvuru Değişiklikleri",
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "KYS başvurularındaki durum, puan ve sertifika değişiklik bildirimleri"
                }
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.createNotificationChannel(channel)
            }
        }

        fun schedule(context: Context, enabled: Boolean, intervalMinutes: Int) {
            val wm = WorkManager.getInstance(context.applicationContext)
            if (!enabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            ensureChannel(context)
            val safeInterval = intervalMinutes.coerceAtLeast(15).toLong()
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = PeriodicWorkRequestBuilder<ChangeCheckWorker>(safeInterval, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            wm.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                req,
            )
        }

        fun showNotification(context: Context, title: String, body: String) {
            ensureChannel(context)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_tab", "changes")
            }
            val pi = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build()

            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notif)
        }
    }
}
