package com.stillness.timer

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

class TimerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        TimerScheduler.ensureNotificationChannels(context)

        val session = TimerStorage.loadSession(context)
        val alertMode = session?.alertMode ?: AlertMode.ALARM
        val durationMs = session?.durationMs ?: 0L

        if (session != null) {
            TimerStorage.markCompleted(context, session, System.currentTimeMillis())
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val durationText = if (durationMs > 0L) {
            "Your hidden interval (${formatDurationHuman(durationMs)}) has gently ended."
        } else {
            "Your hidden meditation interval has gently ended."
        }

        val notification = NotificationCompat.Builder(context, alertMode.channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Session Complete")
            .setContentText(durationText)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(TimerScheduler.NOTIFICATION_ID, notification)
    }
}
