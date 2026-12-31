# Vinod Bala's Call Manager

**App Developer:** `vinod.bala`  
**Target Platform:** Android 10–15 (`minSdk 29`, `targetSdk 35`) — Optimized for **Samsung Galaxy S24 Ultra / One UI**  
**Tech Stack:** Kotlin, Jetpack Compose, Material 3, Room, WorkManager, AlarmManager, Android Telecom (`CallScreeningService`, `InCallService`)

## Features Implemented
1. **Master ON/OFF Toggle** in the persistent top app bar alongside `Developer: vinod.bala`.
2. **6 Profiles:** `WORK`, `HOME`, `MEETING`, `VACATION`, `SLEEP`, and `CUSTOM`.
   - `WORK` is the default active profile when turned ON: all calls ring normally and nothing is blocked.
   - **Auto-Fallback Scheduling:** Day-of-week (`Monday`–`Sunday`) and start/end time windows (including overnight wrap-around windows like `SLEEP` 10:30 PM – 6:30 AM). Outside scheduled profiles, the app automatically reverts to `WORK`.
   - Exact profile transitions via `AlarmManager` + 15-minute `WorkManager` reconciliation + boot/time receivers.
3. **Unlimited Blacklist & Samsung One UI Fallback:**
   - Select unlimited `ContactsContract.Groups` per profile (`HOME`, `MEETING`, `VACATION`, `SLEEP`, `CUSTOM`).
   - If Samsung/One UI restricts ContactsProvider group queries, use the built-in **Individual Contact Picker** or **Create Custom App Group** fallback.
   - **Allowlist behavior:** Any contact or group not in an active blacklist rule rings normally.
   - **Per-group / per-rule schedule** (`Monday`–`Sunday` + ON/OFF times) and **Unknown / Unsaved Numbers** policy (`Allow`, `Silence / Reject`, `Voicemail / Screening`).
4. **Voice Notes & Voicemail Storage Rules:**
   - Built-in `MediaRecorder`/`MediaPlayer` library with 5 pre-seeded slots (+ unlimited extra slots), rename, preview, and re-record.
   - Per-group Voice Note assignment; groups without an assigned voice note use busy/reject behavior.
   - **2-Minute Recording Cap:** Incoming voicemail capture enforces a strict `120,000 ms` (2-minute) max duration and programmatically disconnects (`Call.disconnect()`) if the caller stays connected.
   - **Rolling 10-Message FIFO Retention:** Strictly retains at most 10 voicemails in local phone storage (`filesDir/voicemails/` + Room DB); saving the 11th automatically deletes the oldest message and audio file.

## Build & Run (Android Studio / Gradle)
```bash
cd VinodBalaCallManager
gradle testDebugUnitTest assembleDebug
```
Or open `/home/antigravity/VinodBalaCallManager` in **Android Studio** and run on your **Samsung Galaxy S24 Ultra**.
