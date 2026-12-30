package com.stillness.timer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val session = TimerStorage.loadSession(context) ?: return
        val now = System.currentTimeMillis()
        if (now >= session.targetAt) {
            TimerStorage.markCompleted(context, session, session.targetAt)
        } else {
            TimerScheduler.schedule(context, session.targetAt)
        }
    }
}
