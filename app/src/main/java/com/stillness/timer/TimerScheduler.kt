package com.stillness.timer

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

object TimerScheduler {
    const val NOTIFICATION_ID = 1001
    private const val ALARM_REQUEST_CODE = 2001

    fun ensureNotificationChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // 1. Alarm Tone channel
        if (manager.getNotificationChannel(AlertMode.ALARM.channelId) == null) {
            val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val ch = NotificationChannel(
                AlertMode.ALARM.channelId,
                "Meditation Complete (Alarm)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Plays your alarm tone when a hidden meditation interval ends."
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 400, 300, 400)
                setSound(alarmUri, attrs)
            }
            manager.createNotificationChannel(ch)
        }

        // 2. Gentle Chime channel
        if (manager.getNotificationChannel(AlertMode.GENTLE.channelId) == null) {
            val notifUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val ch = NotificationChannel(
                AlertMode.GENTLE.channelId,
                "Meditation Complete (Gentle)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Plays a gentle notification chime when a hidden interval ends."
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 250, 200, 250)
                setSound(notifUri, attrs)
            }
            manager.createNotificationChannel(ch)
        }

        // 3. Vibrate Only channel
        if (manager.getNotificationChannel(AlertMode.VIBRATE.channelId) == null) {
            val ch = NotificationChannel(
                AlertMode.VIBRATE.channelId,
                "Meditation Complete (Vibrate Only)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Silently vibrates when a hidden meditation interval ends."
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 300, 500)
                setSound(null, null)
            }
            manager.createNotificationChannel(ch)
        }
    }

    fun previewAlert(context: Context, mode: AlertMode) {
        when (mode) {
            AlertMode.VIBRATE -> {
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                    vm.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                }
                vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 250, 150, 250), -1))
            }
            AlertMode.GENTLE -> {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                RingtoneManager.getRingtone(context, uri)?.play()
            }
            AlertMode.ALARM -> {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                RingtoneManager.getRingtone(context, uri)?.play()
            }
        }
    }

    fun schedule(context: Context, targetAtMillis: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = buildPendingIntent(context)

        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                targetAtMillis,
                pendingIntent
            )
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                targetAtMillis,
                pendingIntent
            )
        }
    }

    fun cancel(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(buildPendingIntent(context))
    }

    private fun buildPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, TimerAlarmReceiver::class.java)
        return PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
