package com.stillness.timer

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom

data class ActiveTimerSession(
    val startedAt: Long,
    val targetAt: Long,
    val durationMs: Long,
    val windowLabel: String,
    val alertMode: AlertMode
)

data class SessionLogEntry(
    val id: Long, // startedAt timestamp used as unique ID to prevent duplicate logs
    val startedAt: Long,
    val endedAt: Long,
    val windowLabel: String,
    val chosenDurationMs: Long,
    val actualDurationMs: Long,
    val optedOut: Boolean,
    val note: String = ""
)

object TimerStorage {
    private const val PREFS_NAME = "stillness_timer_prefs"
    private const val KEY_ACTIVE = "is_active"
    private const val KEY_STARTED_AT = "started_at"
    private const val KEY_TARGET_AT = "target_at"
    private const val KEY_DURATION_MS = "duration_ms"
    private const val KEY_WINDOW_LABEL = "window_label"
    private const val KEY_ALERT_MODE = "alert_mode"
    private const val KEY_COMPLETED_ID = "completed_id"
    private const val KEY_COMPLETED_DURATION = "completed_duration_ms"
    private const val KEY_LOG_JSON = "session_log_json"
    private const val KEY_PREF_ALERT_MODE = "pref_alert_mode"
    private const val KEY_PREF_PREP_SECONDS = "pref_prep_seconds"
    private const val KEY_PREF_KEEP_AWAKE = "pref_keep_awake"

    private val secureRandom = SecureRandom()

    /**
     * Generates a cryptographically strong uniform random Long in [minMs, maxMs] inclusive.
     */
    fun randomDurationMs(minMs: Long, maxMs: Long): Long {
        if (maxMs <= minMs) return minMs
        val span = maxMs - minMs
        val bound = span + 1L
        if (bound <= 0L) return minMs
        var r = secureRandom.nextLong() and Long.MAX_VALUE
        val m = bound - 1L
        if ((bound and m) == 0L) {
            r = r and m
        } else {
            var u = r
            while (u - (u % bound) + m < 0L) {
                u = secureRandom.nextLong() and Long.MAX_VALUE
            }
            r = u % bound
        }
        return minMs + r
    }

    // Preferences
    fun savePreferences(context: Context, alertMode: AlertMode, prepSeconds: Int, keepAwake: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_PREF_ALERT_MODE, alertMode.name)
            .putInt(KEY_PREF_PREP_SECONDS, prepSeconds)
            .putBoolean(KEY_PREF_KEEP_AWAKE, keepAwake)
            .apply()
    }

    fun getPreferredAlertMode(context: Context): AlertMode {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PREF_ALERT_MODE, AlertMode.ALARM.name)
        return AlertMode.fromName(raw)
    }

    fun getPreferredPrepSeconds(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_PREF_PREP_SECONDS, 0)

    fun getPreferredKeepAwake(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_PREF_KEEP_AWAKE, false)

    // Active Session
    fun saveSession(context: Context, session: ActiveTimerSession) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_ACTIVE, true)
            .putLong(KEY_STARTED_AT, session.startedAt)
            .putLong(KEY_TARGET_AT, session.targetAt)
            .putLong(KEY_DURATION_MS, session.durationMs)
            .putString(KEY_WINDOW_LABEL, session.windowLabel)
            .putString(KEY_ALERT_MODE, session.alertMode.name)
            .remove(KEY_COMPLETED_DURATION)
            .remove(KEY_COMPLETED_ID)
            .apply()
    }

    fun loadSession(context: Context): ActiveTimerSession? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_ACTIVE, false)) return null
        val startedAt = prefs.getLong(KEY_STARTED_AT, 0L)
        val targetAt = prefs.getLong(KEY_TARGET_AT, 0L)
        val durationMs = prefs.getLong(KEY_DURATION_MS, 0L)
        val label = prefs.getString(KEY_WINDOW_LABEL, "") ?: ""
        val alertMode = AlertMode.fromName(prefs.getString(KEY_ALERT_MODE, AlertMode.ALARM.name))
        if (targetAt <= 0L) return null
        return ActiveTimerSession(startedAt, targetAt, durationMs, label, alertMode)
    }

    fun clearSession(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_ACTIVE, false)
            .remove(KEY_STARTED_AT)
            .remove(KEY_TARGET_AT)
            .remove(KEY_DURATION_MS)
            .remove(KEY_WINDOW_LABEL)
            .remove(KEY_ALERT_MODE)
            .apply()
    }

    fun markCompleted(context: Context, session: ActiveTimerSession, endedAt: Long) {
        appendLogEntry(
            context,
            SessionLogEntry(
                id = session.startedAt,
                startedAt = session.startedAt,
                endedAt = endedAt,
                windowLabel = session.windowLabel,
                chosenDurationMs = session.durationMs,
                actualDurationMs = session.durationMs,
                optedOut = false
            )
        )
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_ACTIVE, false)
            .putLong(KEY_COMPLETED_ID, session.startedAt)
            .putLong(KEY_COMPLETED_DURATION, session.durationMs)
            .apply()
    }

    fun consumeCompletedSession(context: Context): Pair<Long, Long>? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY_COMPLETED_DURATION)) return null
        val id = prefs.getLong(KEY_COMPLETED_ID, 0L)
        val duration = prefs.getLong(KEY_COMPLETED_DURATION, -1L)
        prefs.edit()
            .remove(KEY_COMPLETED_DURATION)
            .remove(KEY_COMPLETED_ID)
            .apply()
        return if (duration >= 0L) Pair(id, duration) else null
    }

    // Session Log CRUD
    fun loadLog(context: Context): List<SessionLogEntry> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LOG_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<SessionLogEntry>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list += SessionLogEntry(
                    id = obj.getLong("id"),
                    startedAt = obj.getLong("startedAt"),
                    endedAt = obj.getLong("endedAt"),
                    windowLabel = obj.optString("windowLabel", ""),
                    chosenDurationMs = obj.getLong("chosenDurationMs"),
                    actualDurationMs = obj.getLong("actualDurationMs"),
                    optedOut = obj.getBoolean("optedOut"),
                    note = obj.optString("note", "")
                )
            }
            list.sortedByDescending { it.startedAt }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveLog(context: Context, entries: List<SessionLogEntry>) {
        val arr = JSONArray()
        entries.forEach { e ->
            val obj = JSONObject().apply {
                put("id", e.id)
                put("startedAt", e.startedAt)
                put("endedAt", e.endedAt)
                put("windowLabel", e.windowLabel)
                put("chosenDurationMs", e.chosenDurationMs)
                put("actualDurationMs", e.actualDurationMs)
                put("optedOut", e.optedOut)
                put("note", e.note)
            }
            arr.put(obj)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_LOG_JSON, arr.toString())
            .apply()
    }

    fun appendLogEntry(context: Context, entry: SessionLogEntry) {
        val current = loadLog(context).toMutableList()
        if (current.any { it.id == entry.id }) return // Deduplicate
        current.add(0, entry)
        saveLog(context, current)
    }

    fun updateLogNote(context: Context, entryId: Long, note: String) {
        val updated = loadLog(context).map { entry ->
            if (entry.id == entryId) entry.copy(note = note.trim()) else entry
        }
        saveLog(context, updated)
    }

    fun deleteLogEntry(context: Context, entryId: Long) {
        val updated = loadLog(context).filterNot { it.id == entryId }
        saveLog(context, updated)
    }

    fun clearLog(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .remove(KEY_LOG_JSON)
            .apply()
    }
}
