# Stillness — Random Meditation Timer (Android)

A native Android app (Kotlin + Jetpack Compose) that picks a cryptographically random duration within your chosen window (**Minutes, Hours, Days, Weeks, or Months**), keeps the chosen time completely hidden (**Timer Set**), rings reliably even while your phone is locked or asleep, lets you **Opt Out** anytime, and keeps a full **Session Log**.

## Features

- **Blind Random Timer:** Choose any "From" and "To" range across Minutes, Hours, Days, Weeks, or Months (30d). Uses `java.security.SecureRandom` with unbiased 64-bit rejection sampling.
- **Session Log & Stats:** Automatically logs every session with start date & time, window range, randomly chosen duration, actual time meditated, **Completed** vs. **Opted Out** status, and optional post-session reflection notes. Filter by All / Completed / Opted Out and view summary stats.
- **Preparation Delay & Keep Awake:** Optional 5s or 10s settle-in delay before the hidden timer begins, plus an optional "Keep screen awake" toggle for shorter sessions.
- **Alert Modes:** Choose Alarm Sound, Gentle Notification, or Vibrate Only (with a live Test button).
- **Background & Reboot Reliable:** Uses `AlarmManager` (`setExactAndAllowWhileIdle` with graceful fallback) and `BootReceiver` so multi-day or multi-month timers survive Doze mode and device restarts.

## How to Build & Install on Your Phone

1. Install **Android Studio** (Ladybug or newer) on your computer.
2. Unzip `StillnessTimer_Android.zip` and open the `StillnessTimer` folder in Android Studio.
3. Wait for Gradle Sync to finish, then either:
   - **Direct install:** Connect your Android phone via USB (with USB Debugging enabled) and click **Run (▶)**.
   - **APK file:** Go to **Build → Build Bundle(s) / APK(s) → Build APK(s)**, then copy `app/build/outputs/apk/debug/app-debug.apk` to your phone and tap it to install.
