package com.lena.study.core

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.lena.study.LenaApp
import com.lena.study.MainActivity
import com.lena.study.R
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

class ReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repo = (applicationContext as? LenaApp)?.stateRepo ?: StateRepository(applicationContext)
        val prefs = repo.loadNativePrefs()
        if (!prefs.reminderEnabled) return Result.success()

        val state = repo.loadState()
        val now = System.currentTimeMillis()
        val today = SrsEngine.localDay(now)
        if (state.tasks[today] == true) return Result.success()

        val due = state.words.values.count { SrsEngine.isTouched(it) && it.due <= now }
        postGentleNotification(due)
        return Result.success()
    }

    private fun postGentleNotification(dueCount: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val mgr = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "每日温和复习提醒",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "每天傍晚提醒你和 Lena 聊几句词，已完成今日任务则静默跳过。"
            }
            mgr.createNotificationChannel(channel)
        }

        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            applicationContext,
            101,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val body = if (dueCount > 0) {
            "有 $dueCount 个熟词到了复习窗口，聊三分钟就够。"
        } else {
            "今晚有空的话，来和 Lena 聊几句新词吧。"
        }

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_chat)
            .setContentTitle("Lena 英语伴读")
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        mgr.notify(NOTIFICATION_ID, notification)
    }

    companion object {
        private const val WORK_NAME = "lena_daily_gentle_reminder"
        private const val CHANNEL_ID = "lena_daily_reminder"
        private const val NOTIFICATION_ID = 4108

        fun schedule(context: Context, enabled: Boolean, hour: Int) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val safeHour = hour.coerceIn(7, 23)
            val now = LocalDateTime.now()
            var next = now.withHour(safeHour).withMinute(0).withSecond(0).withNano(0)
            if (!next.isAfter(now)) next = next.plusDays(1)
            val delayMin = Duration.between(now, next).toMinutes().coerceAtLeast(1L)

            val req = PeriodicWorkRequestBuilder<ReminderWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(delayMin, TimeUnit.MINUTES)
                .build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
        }
    }
}
