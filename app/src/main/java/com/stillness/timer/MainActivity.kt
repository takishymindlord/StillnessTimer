package com.stillness.timer

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlin.math.roundToLong

private val BgDeep = Color(0xFF121513)
private val BgCard = Color(0xFF1A1F1C)
private val BgInput = Color(0xFF141816)
private val AccentSage = Color(0xFF8FB396)
private val AccentAmber = Color(0xFFC4AF8B)
private val TextSand = Color(0xFFE8E3D9)
private val TextMuted = Color(0xFF98A29B)
private val BorderSoft = Color(0x22C3D2C6)
private val DangerSoft = Color(0xFFC96F6F)

private enum class AppTab { TIMER, LOG }
private enum class LogFilter(val label: String) { ALL("All"), COMPLETED("Completed"), OPTED_OUT("Opted Out") }

private sealed interface TimerScreenState {
    data object Setup : TimerScreenState
    data class Preparing(
        val secondsLeft: Int,
        val minMs: Long,
        val maxMs: Long,
        val windowLabel: String,
        val alertMode: AlertMode
    ) : TimerScreenState
    data class Active(val session: ActiveTimerSession) : TimerScreenState
    data class Completed(val sessionId: Long, val durationMs: Long) : TimerScreenState
    data class OptedOut(val sessionId: Long, val elapsedMs: Long, val hiddenDurationMs: Long) : TimerScreenState
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TimerScheduler.ensureNotificationChannels(this)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = AccentSage,
                    onPrimary = Color(0xFF111613),
                    background = BgDeep,
                    surface = BgCard,
                    onBackground = TextSand,
                    onSurface = TextSand
                )
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = BgDeep
                ) {
                    StillnessApp()
                }
            }
        }
    }
}

@Composable
private fun StillnessApp() {
    val context = LocalContext.current
    val activity = context as? Activity

    var currentTab by remember { mutableStateOf(AppTab.TIMER) }
    var sessionLog by remember { mutableStateOf(TimerStorage.loadLog(context)) }
    var logFilter by remember { mutableStateOf(LogFilter.ALL) }
    var showClearLogDialog by remember { mutableStateOf(false) }

    var alertMode by remember { mutableStateOf(TimerStorage.getPreferredAlertMode(context)) }
    var prepSeconds by remember { mutableIntStateOf(TimerStorage.getPreferredPrepSeconds(context)) }
    var keepAwake by remember { mutableStateOf(TimerStorage.getPreferredKeepAwake(context)) }

    var screenState by remember {
        mutableStateOf<TimerScreenState>(
            run {
                val completed = TimerStorage.consumeCompletedSession(context)
                if (completed != null) {
                    TimerScreenState.Completed(completed.first, completed.second)
                } else {
                    val existing = TimerStorage.loadSession(context)
                    if (existing != null) {
                        val now = System.currentTimeMillis()
                        if (now >= existing.targetAt) {
                            TimerStorage.markCompleted(context, existing, existing.targetAt)
                            TimerStorage.consumeCompletedSession(context)
                            TimerScreenState.Completed(existing.startedAt, existing.durationMs)
                        } else {
                            TimerScreenState.Active(existing)
                        }
                    } else {
                        TimerScreenState.Setup
                    }
                }
            }
        )
    }

    var fromValue by remember { mutableStateOf("15") }
    var fromUnit by remember { mutableStateOf(TimerUnit.MINUTES) }
    var toValue by remember { mutableStateOf("24") }
    var toUnit by remember { mutableStateOf(TimerUnit.HOURS) }
    var showOptOutDialog by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* User responded to notification permission */ }

    fun refreshLog() {
        sessionLog = TimerStorage.loadLog(context)
    }

    fun launchHiddenTimer(minMs: Long, maxMs: Long, windowLabel: String, mode: AlertMode) {
        val chosenMs = TimerStorage.randomDurationMs(minMs, maxMs)
        val now = System.currentTimeMillis()
        val session = ActiveTimerSession(
            startedAt = now,
            targetAt = now + chosenMs,
            durationMs = chosenMs,
            windowLabel = windowLabel,
            alertMode = mode
        )
        TimerStorage.saveSession(context, session)
        TimerScheduler.schedule(context, session.targetAt)
        screenState = TimerScreenState.Active(session)
    }

    // Keep screen awake while active if toggle is enabled
    val shouldKeepAwake = keepAwake && (screenState is TimerScreenState.Active || screenState is TimerScreenState.Preparing)
    DisposableEffect(shouldKeepAwake) {
        if (shouldKeepAwake) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Preparation countdown effect
    LaunchedEffect(screenState) {
        val prep = screenState as? TimerScreenState.Preparing ?: return@LaunchedEffect
        if (prep.secondsLeft <= 0) {
            launchHiddenTimer(prep.minMs, prep.maxMs, prep.windowLabel, prep.alertMode)
        } else {
            delay(1000L)
            screenState = prep.copy(secondsLeft = prep.secondsLeft - 1)
        }
    }

    // Active timer foreground poll
    LaunchedEffect(screenState) {
        val active = screenState as? TimerScreenState.Active ?: return@LaunchedEffect
        while (true) {
            val now = System.currentTimeMillis()
            if (now >= active.session.targetAt) {
                TimerStorage.markCompleted(context, active.session, now)
                TimerStorage.consumeCompletedSession(context)
                refreshLog()
                screenState = TimerScreenState.Completed(active.session.startedAt, active.session.durationMs)
                break
            }
            delay(1000L)
        }
    }

    Scaffold(
        containerColor = BgDeep,
        bottomBar = {
            NavigationBar(
                containerColor = BgCard,
                tonalElevation = 0.dp
            ) {
                NavigationBarItem(
                    selected = currentTab == AppTab.TIMER,
                    onClick = { currentTab = AppTab.TIMER },
                    icon = { Icon(Icons.Default.Timer, contentDescription = "Timer") },
                    label = { Text("Timer") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = BgDeep,
                        selectedTextColor = AccentSage,
                        indicatorColor = AccentSage,
                        unselectedIconColor = TextMuted,
                        unselectedTextColor = TextMuted
                    )
                )
                NavigationBarItem(
                    selected = currentTab == AppTab.LOG,
                    onClick = {
                        refreshLog()
                        currentTab = AppTab.LOG
                    },
                    icon = { Icon(Icons.Default.History, contentDescription = "Session Log") },
                    label = { Text("Log (${sessionLog.size})") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = BgDeep,
                        selectedTextColor = AccentSage,
                        indicatorColor = AccentSage,
                        unselectedIconColor = TextMuted,
                        unselectedTextColor = TextMuted
                    )
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (currentTab == AppTab.TIMER) {
                // Header
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(AccentSage.copy(alpha = 0.12f))
                        .border(1.dp, AccentSage.copy(alpha = 0.25f), RoundedCornerShape(50))
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "BLIND INTERVAL TIMER",
                        color = AccentSage,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.2.sp
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text("Stillness", color = TextSand, fontSize = 28.sp, fontWeight = FontWeight.Light)
                Text(
                    text = "Set a window. Let chance choose the moment.",
                    color = TextMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 4.dp, bottom = 20.dp)
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    color = BgCard,
                    border = BorderStroke(1.dp, BorderSoft)
                ) {
                    Box(modifier = Modifier.padding(22.dp)) {
                        when (val state = screenState) {
                            is TimerScreenState.Setup -> {
                                SetupContent(
                                    fromValue = fromValue,
                                    fromUnit = fromUnit,
                                    toValue = toValue,
                                    toUnit = toUnit,
                                    alertMode = alertMode,
                                    prepSeconds = prepSeconds,
                                    keepAwake = keepAwake,
                                    onFromValueChange = { fromValue = it },
                                    onFromUnitChange = { fromUnit = it },
                                    onToValueChange = { toValue = it },
                                    onToUnitChange = { toUnit = it },
                                    onAlertModeChange = {
                                        alertMode = it
                                        TimerStorage.savePreferences(context, alertMode, prepSeconds, keepAwake)
                                    },
                                    onTestAlert = { TimerScheduler.previewAlert(context, alertMode) },
                                    onPrepSecondsChange = {
                                        prepSeconds = it
                                        TimerStorage.savePreferences(context, alertMode, prepSeconds, keepAwake)
                                    },
                                    onKeepAwakeChange = {
                                        keepAwake = it
                                        TimerStorage.savePreferences(context, alertMode, prepSeconds, keepAwake)
                                    },
                                    onSwap = {
                                        val fv = fromValue
                                        val fu = fromUnit
                                        fromValue = toValue
                                        fromUnit = toUnit
                                        toValue = fv
                                        toUnit = fu
                                    },
                                    onStart = { minMs, maxMs, windowLabel ->
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            val granted = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.POST_NOTIFICATIONS
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (!granted) {
                                                notificationPermissionLauncher.launch(
                                                    Manifest.permission.POST_NOTIFICATIONS
                                                )
                                            }
                                        }
                                        if (prepSeconds > 0) {
                                            screenState = TimerScreenState.Preparing(
                                                secondsLeft = prepSeconds,
                                                minMs = minMs,
                                                maxMs = maxMs,
                                                windowLabel = windowLabel,
                                                alertMode = alertMode
                                            )
                                        } else {
                                            launchHiddenTimer(minMs, maxMs, windowLabel, alertMode)
                                        }
                                    }
                                )
                            }

                            is TimerScreenState.Preparing -> {
                                PreparingContent(
                                    secondsLeft = state.secondsLeft,
                                    onCancel = { screenState = TimerScreenState.Setup }
                                )
                            }

                            is TimerScreenState.Active -> {
                                ActiveContent(
                                    windowLabel = state.session.windowLabel,
                                    alertMode = state.session.alertMode,
                                    onOptOutClick = { showOptOutDialog = true }
                                )
                            }

                            is TimerScreenState.Completed -> {
                                CompletedContent(
                                    durationMs = state.durationMs,
                                    onSaveNote = { note ->
                                        if (note.isNotBlank()) {
                                            TimerStorage.updateLogNote(context, state.sessionId, note)
                                            refreshLog()
                                        }
                                        screenState = TimerScreenState.Setup
                                    }
                                )
                            }

                            is TimerScreenState.OptedOut -> {
                                OptedOutContent(
                                    elapsedMs = state.elapsedMs,
                                    hiddenDurationMs = state.hiddenDurationMs,
                                    onSaveNote = { note ->
                                        if (note.isNotBlank()) {
                                            TimerStorage.updateLogNote(context, state.sessionId, note)
                                            refreshLog()
                                        }
                                        screenState = TimerScreenState.Setup
                                    }
                                )
                            }
                        }
                    }
                }
            } else {
                // SESSION LOG TAB
                LogScreenContent(
                    entries = sessionLog,
                    filter = logFilter,
                    onFilterChange = { logFilter = it },
                    onDeleteEntry = { id ->
                        TimerStorage.deleteLogEntry(context, id)
                        refreshLog()
                    },
                    onRequestClearAll = { showClearLogDialog = true }
                )
            }
        }
    }

    if (showOptOutDialog) {
        val active = screenState as? TimerScreenState.Active
        AlertDialog(
            onDismissRequest = { showOptOutDialog = false },
            containerColor = BgCard,
            titleContentColor = TextSand,
            textContentColor = TextMuted,
            title = { Text("Opt out of this session?", fontWeight = FontWeight.Medium) },
            text = { Text("This will cancel your active hidden timer and record the session as opted out in your log.") },
            dismissButton = {
                TextButton(onClick = { showOptOutDialog = false }) {
                    Text("Keep Going", color = TextSand)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showOptOutDialog = false
                        TimerScheduler.cancel(context)
                        TimerStorage.clearSession(context)
                        if (active != null) {
                            val now = System.currentTimeMillis()
                            val elapsed = (now - active.session.startedAt).coerceAtLeast(0L)
                            TimerStorage.appendLogEntry(
                                context,
                                SessionLogEntry(
                                    id = active.session.startedAt,
                                    startedAt = active.session.startedAt,
                                    endedAt = now,
                                    windowLabel = active.session.windowLabel,
                                    chosenDurationMs = active.session.durationMs,
                                    actualDurationMs = elapsed,
                                    optedOut = true
                                )
                            )
                            refreshLog()
                            screenState = TimerScreenState.OptedOut(
                                sessionId = active.session.startedAt,
                                elapsedMs = elapsed,
                                hiddenDurationMs = active.session.durationMs
                            )
                        } else {
                            screenState = TimerScreenState.Setup
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DangerSoft,
                        contentColor = Color(0xFF140D0D)
                    )
                ) {
                    Text("Yes, Opt Out", fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    if (showClearLogDialog) {
        AlertDialog(
            onDismissRequest = { showClearLogDialog = false },
            containerColor = BgCard,
            titleContentColor = TextSand,
            textContentColor = TextMuted,
            title = { Text("Clear all session history?", fontWeight = FontWeight.Medium) },
            text = { Text("This permanently deletes all logged meditation sessions.") },
            dismissButton = {
                TextButton(onClick = { showClearLogDialog = false }) {
                    Text("Cancel", color = TextSand)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearLogDialog = false
                        TimerStorage.clearLog(context)
                        refreshLog()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DangerSoft,
                        contentColor = Color(0xFF140D0D)
                    )
                ) {
                    Text("Clear Log", fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}

@Composable
private fun SetupContent(
    fromValue: String,
    fromUnit: TimerUnit,
    toValue: String,
    toUnit: TimerUnit,
    alertMode: AlertMode,
    prepSeconds: Int,
    keepAwake: Boolean,
    onFromValueChange: (String) -> Unit,
    onFromUnitChange: (TimerUnit) -> Unit,
    onToValueChange: (String) -> Unit,
    onToUnitChange: (TimerUnit) -> Unit,
    onAlertModeChange: (AlertMode) -> Unit,
    onTestAlert: () -> Unit,
    onPrepSecondsChange: (Int) -> Unit,
    onKeepAwakeChange: (Boolean) -> Unit,
    onSwap: () -> Unit,
    onStart: (minMs: Long, maxMs: Long, windowLabel: String) -> Unit
) {
    val parsedFrom = fromValue.toDoubleOrNull()
    val parsedTo = toValue.toDoubleOrNull()
    val fromMs = parsedFrom?.let { (it * fromUnit.millis).roundToLong() }
    val toMs = parsedTo?.let { (it * toUnit.millis).roundToLong() }

    val errorMessage: String?
    val canSwap: Boolean
    when {
        parsedFrom == null || parsedTo == null || parsedFrom <= 0.0 || parsedTo <= 0.0 -> {
            errorMessage = "Enter positive values for both From and To."
            canSwap = false
        }
        fromMs == null || fromMs < 60_000L -> {
            errorMessage = "Minimum duration must be at least 1 minute."
            canSwap = false
        }
        toMs == null || fromMs > toMs -> {
            errorMessage = "Your \"From\" time is longer than your \"To\" time."
            canSwap = true
        }
        else -> {
            errorMessage = null
            canSwap = false
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Quick Presets
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "QUICK WINDOWS",
                color = TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PresetChip("5m – 20m", Modifier.weight(1f)) {
                    onFromValueChange("5"); onFromUnitChange(TimerUnit.MINUTES)
                    onToValueChange("20"); onToUnitChange(TimerUnit.MINUTES)
                }
                PresetChip("15m – 1h", Modifier.weight(1f)) {
                    onFromValueChange("15"); onFromUnitChange(TimerUnit.MINUTES)
                    onToValueChange("1"); onToUnitChange(TimerUnit.HOURS)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PresetChip("15m – 24h", Modifier.weight(1f)) {
                    onFromValueChange("15"); onFromUnitChange(TimerUnit.MINUTES)
                    onToValueChange("24"); onToUnitChange(TimerUnit.HOURS)
                }
                PresetChip("1d – 2w", Modifier.weight(1f)) {
                    onFromValueChange("1"); onFromUnitChange(TimerUnit.DAYS)
                    onToValueChange("2"); onToUnitChange(TimerUnit.WEEKS)
                }
            }
        }

        // FROM & TO
        BoundInputCard(
            label = "FROM (MINIMUM)",
            labelColor = AccentSage,
            value = fromValue,
            unit = fromUnit,
            onValueChange = onFromValueChange,
            onUnitChange = onFromUnitChange
        )
        BoundInputCard(
            label = "TO (MAXIMUM)",
            labelColor = AccentAmber,
            value = toValue,
            unit = toUnit,
            onValueChange = onToValueChange,
            onUnitChange = onToUnitChange
        )

        // Alert Mode + Test
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "COMPLETION ALERT",
                    color = TextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.sp
                )
                TextButton(onClick = onTestAlert) {
                    Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(14.dp), tint = AccentSage)
                    Spacer(Modifier.width(4.dp))
                    Text("Test", color = AccentSage, fontSize = 12.sp)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AlertMode.entries.forEach { mode ->
                    val selected = mode == alertMode
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onAlertModeChange(mode) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) AccentSage.copy(alpha = 0.18f) else BgInput,
                        border = BorderStroke(1.dp, if (selected) AccentSage else BorderSoft)
                    ) {
                        Text(
                            text = mode.label,
                            color = if (selected) AccentSage else TextMuted,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp)
                        )
                    }
                }
            }
        }

        // Preparation Delay & Keep Awake
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(BgInput)
                .border(1.dp, BorderSoft, RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Settle-in delay", color = TextSand, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0, 5, 10).forEach { sec ->
                        val selected = prepSeconds == sec
                        Surface(
                            modifier = Modifier.clickable { onPrepSecondsChange(sec) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) AccentSage.copy(alpha = 0.2f) else BgCard,
                            border = BorderStroke(1.dp, if (selected) AccentSage else BorderSoft)
                        ) {
                            Text(
                                text = if (sec == 0) "Off" else "${sec}s",
                                color = if (selected) AccentSage else TextMuted,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Keep screen awake", color = TextSand, fontSize = 13.sp)
                    Text("Optional for shorter sessions", color = TextMuted, fontSize = 11.sp)
                }
                Switch(
                    checked = keepAwake,
                    onCheckedChange = onKeepAwakeChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = BgDeep,
                        checkedTrackColor = AccentSage
                    )
                )
            }
        }

        // Validation Banner
        if (errorMessage != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF3A2222))
                    .border(1.dp, DangerSoft.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = errorMessage,
                    color = Color(0xFFF3B5B5),
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                if (canSwap) {
                    TextButton(onClick = onSwap) {
                        Text("Swap", color = Color.White, fontSize = 12.sp)
                    }
                }
            }
        }

        // Randomize CTA
        Button(
            onClick = {
                if (errorMessage == null && fromMs != null && toMs != null && parsedFrom != null && parsedTo != null) {
                    val label = "${fromUnit.formatValue(parsedFrom)} — ${toUnit.formatValue(parsedTo)}"
                    onStart(fromMs, toMs, label)
                }
            },
            enabled = errorMessage == null,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = AccentSage,
                contentColor = Color(0xFF111613)
            )
        ) {
            Icon(Icons.Default.Shuffle, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Randomize & Set Timer", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        }

        Text(
            text = "Uses cryptographic SecureRandom. The chosen duration stays completely hidden.",
            color = TextMuted.copy(alpha = 0.8f),
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun PreparingContent(secondsLeft: Int, onCancel: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Text("SETTLE IN", color = AccentSage, fontSize = 12.sp, letterSpacing = 1.5.sp)
        Text(
            text = "$secondsLeft",
            color = TextSand,
            fontSize = 56.sp,
            fontWeight = FontWeight.ExtraLight
        )
        Text(
            text = "Close your eyes. Your hidden timer will begin shortly.",
            color = TextMuted,
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
        OutlinedButton(
            onClick = onCancel,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, BorderSoft)
        ) {
            Text("Cancel", color = TextSand)
        }
    }
}

@Composable
private fun PresetChip(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = BgInput,
        border = BorderStroke(1.dp, BorderSoft)
    ) {
        Text(
            text = label,
            color = TextSand,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 10.dp)
        )
    }
}

@Composable
private fun BoundInputCard(
    label: String,
    labelColor: Color,
    value: String,
    unit: TimerUnit,
    onValueChange: (String) -> Unit,
    onUnitChange: (TimerUnit) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(BgInput)
            .border(1.dp, BorderSoft, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            color = labelColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 1.sp
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(0.45f),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentSage,
                    unfocusedBorderColor = BorderSoft,
                    focusedTextColor = TextSand,
                    unfocusedTextColor = TextSand,
                    cursorColor = AccentSage
                )
            )
            Box(modifier = Modifier.weight(0.55f)) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .clickable { expanded = true },
                    shape = RoundedCornerShape(12.dp),
                    color = BgCard,
                    border = BorderStroke(1.dp, BorderSoft)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(unit.displayName, color = TextSand, fontSize = 14.sp)
                        Icon(
                            Icons.Default.ArrowDropDown,
                            contentDescription = "Choose unit",
                            tint = TextMuted
                        )
                    }
                }
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                    modifier = Modifier.background(BgCard)
                ) {
                    TimerUnit.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.displayName, color = TextSand) },
                            onClick = {
                                onUnitChange(option)
                                expanded = false
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveContent(windowLabel: String, alertMode: AlertMode, onOptOutClick: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "breathing")
    val outerScale by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(4000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "outerScale"
    )
    val innerScale by transition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(4000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "innerScale"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Box(
            modifier = Modifier.size(180.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(170.dp)
                    .scale(outerScale)
                    .clip(CircleShape)
                    .background(AccentSage.copy(alpha = 0.08f))
                    .border(1.dp, AccentSage.copy(alpha = 0.35f), CircleShape)
            )
            Box(
                modifier = Modifier
                    .size(130.dp)
                    .scale(innerScale)
                    .clip(CircleShape)
                    .background(AccentSage.copy(alpha = 0.14f))
                    .border(1.dp, AccentSage.copy(alpha = 0.5f), CircleShape)
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(AccentSage)
                )
                Spacer(Modifier.height(8.dp))
                Text("Timer Set", color = TextSand, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                Text("HIDDEN", color = AccentSage, fontSize = 11.sp, letterSpacing = 1.5.sp)
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "A random moment has been chosen within:",
                color = TextMuted,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(BgInput)
                    .border(1.dp, BorderSoft, RoundedCornerShape(50))
                    .padding(horizontal = 16.dp, vertical = 7.dp)
            ) {
                Text(windowLabel, color = TextSand, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
            Text(
                text = "Alert: ${alertMode.label} • You can lock your phone.",
                color = TextMuted.copy(alpha = 0.75f),
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )
        }

        OutlinedButton(
            onClick = onOptOutClick,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, BorderSoft)
        ) {
            Text("Opt Out", color = TextSand)
        }
    }
}

@Composable
private fun CompletedContent(durationMs: Long, onSaveNote: (String) -> Unit) {
    var note by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(AccentSage.copy(alpha = 0.15f))
                .border(1.dp, AccentSage.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Check, contentDescription = null, tint = AccentSage, modifier = Modifier.size(32.dp))
        }
        Text("Session Complete", color = TextSand, fontSize = 24.sp, fontWeight = FontWeight.Light)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(BgInput)
                .border(1.dp, BorderSoft, RoundedCornerShape(16.dp))
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("CHOSEN DURATION", color = TextMuted, fontSize = 11.sp, letterSpacing = 1.sp)
            Spacer(Modifier.height(4.dp))
            Text(
                text = formatDurationHuman(durationMs),
                color = AccentSage,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium
            )
        }

        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text("Optional reflection note", color = TextMuted, fontSize = 12.sp) },
            placeholder = { Text("How did the session feel?", color = TextMuted.copy(alpha = 0.6f), fontSize = 13.sp) },
            modifier = Modifier.fillMaxWidth(),
            maxLines = 3,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AccentSage,
                unfocusedBorderColor = BorderSoft,
                focusedTextColor = TextSand,
                unfocusedTextColor = TextSand
            )
        )

        Button(
            onClick = { onSaveNote(note) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = AccentSage,
                contentColor = Color(0xFF111613)
            )
        ) {
            Text(if (note.isBlank()) "Done & Set Another" else "Save Note & Done", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun OptedOutContent(
    elapsedMs: Long,
    hiddenDurationMs: Long,
    onSaveNote: (String) -> Unit
) {
    var revealed by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Session Ended Early", color = TextSand, fontSize = 22.sp, fontWeight = FontWeight.Light)
        Text(
            text = "You opted out after ${formatDurationHuman(elapsedMs)}.",
            color = TextMuted,
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )
        if (!revealed) {
            TextButton(onClick = { revealed = true }) {
                Text("Reveal what the timer had chosen", color = AccentSage, fontSize = 13.sp)
            }
        } else {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(BgInput)
                    .border(1.dp, BorderSoft, RoundedCornerShape(14.dp))
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text(
                    text = "It had selected ${formatDurationHuman(hiddenDurationMs)}.",
                    color = TextSand,
                    fontSize = 13.sp
                )
            }
        }

        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text("Optional note (logged)", color = TextMuted, fontSize = 12.sp) },
            placeholder = { Text("Any thoughts before stopping?", color = TextMuted.copy(alpha = 0.6f), fontSize = 13.sp) },
            modifier = Modifier.fillMaxWidth(),
            maxLines = 2,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AccentSage,
                unfocusedBorderColor = BorderSoft,
                focusedTextColor = TextSand,
                unfocusedTextColor = TextSand
            )
        )

        Button(
            onClick = { onSaveNote(note) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = AccentSage,
                contentColor = Color(0xFF111613)
            )
        ) {
            Text(if (note.isBlank()) "Back to Setup" else "Save Note & Return", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun LogScreenContent(
    entries: List<SessionLogEntry>,
    filter: LogFilter,
    onFilterChange: (LogFilter) -> Unit,
    onDeleteEntry: (Long) -> Unit,
    onRequestClearAll: () -> Unit
) {
    val completedCount = entries.count { !it.optedOut }
    val totalMeditatedMs = entries.sumOf { it.actualDurationMs }
    val filtered = when (filter) {
        LogFilter.ALL -> entries
        LogFilter.COMPLETED -> entries.filter { !it.optedOut }
        LogFilter.OPTED_OUT -> entries.filter { it.optedOut }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Title Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Session Log", color = TextSand, fontSize = 24.sp, fontWeight = FontWeight.Light)
                Text("Your meditation history & chosen intervals", color = TextMuted, fontSize = 12.sp)
            }
            if (entries.isNotEmpty()) {
                TextButton(onClick = onRequestClearAll) {
                    Text("Clear All", color = DangerSoft, fontSize = 12.sp)
                }
            }
        }

        // Summary Stats Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatCard("Sessions", "${entries.size}", Modifier.weight(1f))
            StatCard("Completed", "$completedCount", Modifier.weight(1f), valueColor = AccentSage)
            StatCard(
                "Total Time",
                if (totalMeditatedMs == 0L) "0 min" else formatDurationHuman(totalMeditatedMs),
                Modifier.weight(1.3f),
                valueColor = AccentAmber
            )
        }

        // Filter Chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LogFilter.entries.forEach { f ->
                val selected = f == filter
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onFilterChange(f) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) AccentSage.copy(alpha = 0.18f) else BgCard,
                    border = BorderStroke(1.dp, if (selected) AccentSage else BorderSoft)
                ) {
                    Text(
                        text = f.label,
                        color = if (selected) AccentSage else TextMuted,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 9.dp)
                    )
                }
            }
        }

        // Entries List
        if (filtered.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = BgCard,
                border = BorderStroke(1.dp, BorderSoft)
            ) {
                Column(
                    modifier = Modifier.padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("No sessions logged yet", color = TextSand, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text(
                        text = "Completed and opted-out timers will automatically appear here with their dates and hidden durations.",
                        color = TextMuted,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                filtered.forEach { entry ->
                    LogEntryCard(entry = entry, onDelete = { onDeleteEntry(entry.id) })
                }
            }
        }
    }
}

@Composable
private fun StatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = TextSand
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = BgCard,
        border = BorderStroke(1.dp, BorderSoft)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(label.uppercase(), color = TextMuted, fontSize = 10.sp, letterSpacing = 0.8.sp)
            Text(value, color = valueColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
private fun LogEntryCard(entry: SessionLogEntry, onDelete: () -> Unit) {
    val badgeBg = if (entry.optedOut) AccentAmber.copy(alpha = 0.16f) else AccentSage.copy(alpha = 0.16f)
    val badgeText = if (entry.optedOut) AccentAmber else AccentSage

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = BgCard,
        border = BorderStroke(1.dp, BorderSoft)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatTimestamp(entry.startedAt),
                    color = TextSand,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(badgeBg)
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = if (entry.optedOut) "Opted Out" else "Completed",
                            color = badgeText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Delete entry",
                            tint = TextMuted.copy(alpha = 0.6f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("CHOSEN TIMER", color = TextMuted, fontSize = 10.sp, letterSpacing = 0.6.sp)
                    Text(
                        text = formatDurationHuman(entry.chosenDurationMs),
                        color = TextSand,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("WINDOW", color = TextMuted, fontSize = 10.sp, letterSpacing = 0.6.sp)
                    Text(
                        text = entry.windowLabel.ifBlank { "—" },
                        color = TextMuted,
                        fontSize = 13.sp
                    )
                }
            }

            if (entry.optedOut) {
                Text(
                    text = "Meditated ${formatDurationHuman(entry.actualDurationMs)} before opting out",
                    color = AccentAmber,
                    fontSize = 12.sp
                )
            }

            if (entry.note.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(BgInput)
                        .padding(10.dp)
                ) {
                    Text(entry.note, color = TextSand.copy(alpha = 0.9f), fontSize = 12.sp)
                }
            }
        }
    }
}
