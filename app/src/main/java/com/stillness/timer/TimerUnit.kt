package com.stillness.timer

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

enum class TimerUnit(
    val displayName: String,
    val singular: String,
    val plural: String,
    val millis: Long
) {
    MINUTES("Minutes", "min", "min", 60_000L),
    HOURS("Hours", "hour", "hours", 3_600_000L),
    DAYS("Days", "day", "days", 86_400_000L),
    WEEKS("Weeks", "week", "weeks", 7L * 86_400_000L),
    MONTHS("Months (30d)", "month", "months", 30L * 86_400_000L);

    fun formatValue(value: Double): String {
        val clean = if (value % 1.0 == 0.0) {
            value.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
        }
        val label = if (value == 1.0) singular else plural
        return "$clean $label"
    }
}

enum class AlertMode(val label: String, val channelId: String) {
    ALARM("Alarm Tone", "stillness_alert_alarm"),
    GENTLE("Gentle Chime", "stillness_alert_gentle"),
    VIBRATE("Vibrate Only", "stillness_alert_vibrate");

    companion object {
        fun fromName(name: String?): AlertMode =
            entries.firstOrNull { it.name == name } ?: ALARM
    }
}

fun formatDurationHuman(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000.0).roundToLong()
    if (totalSeconds < 60L) {
        return "$totalSeconds ${if (totalSeconds == 1L) "second" else "seconds"}"
    }
    var rem = totalSeconds
    val months = rem / (30L * 86_400L)
    rem %= (30L * 86_400L)
    val weeks = rem / (7L * 86_400L)
    rem %= (7L * 86_400L)
    val days = rem / 86_400L
    rem %= 86_400L
    val hours = rem / 3_600L
    rem %= 3_600L
    val minutes = rem / 60L
    val seconds = rem % 60L

    val parts = mutableListOf<String>()
    if (months > 0) parts += "$months ${if (months == 1L) "month" else "months"}"
    if (weeks > 0) parts += "$weeks ${if (weeks == 1L) "week" else "weeks"}"
    if (days > 0) parts += "$days ${if (days == 1L) "day" else "days"}"
    if (hours > 0) parts += "$hours ${if (hours == 1L) "hr" else "hrs"}"
    if (minutes > 0) parts += "$minutes min"
    if (parts.size < 2 && seconds > 0) parts += "$seconds sec"
    return parts.take(3).joinToString(", ")
}

fun formatTimestamp(millis: Long): String {
    val fmt = SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault())
    return fmt.format(Date(millis))
}
