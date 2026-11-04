# Spec: rest-notification (rest timer that works with the phone locked or in another app)

Save as `docs/rest-notification-spec.md`. Run with `/implement-spec docs/rest-notification-spec.md`.
Report to `docs/reports/rest-notification-report.md`. Run order: 3 of 5.

## 0. Ground rules (repeat of CLAUDE.md, all apply)
- Follow `CLAUDE.md`. Do NOT change model strings in `ClaudeAiClient.kt`. Do NOT read `local.properties`.
- No schema change. No new dependencies (platform `NotificationManager`, `Service`, `androidx.core` `NotificationCompat` if already present).
- The ViewModel's rest end time stays the single source of truth; the service only mirrors it.
- Android 14+ rules apply (targetSdk 36): every foreground service needs a declared type and its permission; `POST_NOTIFICATIONS` is a runtime permission (API 33+). **Verify these rules against the current Android docs in the plan** and say which FGS type you chose and why.
- Never weaken or delete existing tests.
- Plan first: where the rest timer lives today (ViewModel state, end time vs countdown), how vibration is triggered, and the manifest.

## 1. Behaviour
- While a workout is in progress and a rest timer runs, an **ongoing notification** shows: title "Rest: <1:23>" (system countdown chronometer: `setUsesChronometer(true)` + `setChronometerCountDown(true)` + `setWhen(endTime)`, so no per-second updates), text "Next: <Barbell bench press>, set <3>", actions **+15s** and **Skip**, tap opens the Workout screen (single top, no new session).
- When rest ends: the ongoing notification is replaced by a high-priority alert "Rest over" / "Set <3> of <Barbell bench press>" with vibration (and the channel's default sound), auto-cancelled when the app comes to the foreground or the next set is ticked.
- In the foreground, behaviour is unchanged (in-app timer + vibration); no duplicate vibration (when the app is resumed, the alert notification is not posted, or is cancelled immediately).
- +15s / Skip from the notification update the same timer the screen shows (through the ViewModel / a shared timer state holder owned by the app, not a second timer).
- Finishing, discarding or leaving the workout stops the service and removes notifications. Process death of the UI with the service alive: the service keeps the notification correct until the end time, then alerts, then stops.

## 2. Implementation constraints
- A foreground service runs only while a rest timer is active (start on rest start, stop at rest end + alert, or on skip). Pick the FGS type allowed for this use on API 34+ (likely `specialUse` with a `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` explanation "Workout rest timer"; `shortService` is NOT suitable because rests can exceed 3 minutes); declare it and its permission in the manifest. Document the choice in the report (sideloaded FYP app; Play review would need justification).
- Two notification channels: "Rest timer" (low importance, ongoing, silent) and "Rest over" (high importance, vibration). Names user-visible and clear.
- `POST_NOTIFICATIONS`: request lazily the first time a rest timer starts in a workout (one dialog per install; if denied, everything still works in-app and Settings shows "Notifications off" with a button to the system settings). Never request on app start.
- Settings (existing `SettingsRepository`): switch "Rest timer notifications" (default on). Off = no service, in-app only.

## 3. Tests (JVM where possible)
- Pure helpers: notification text builder ("Rest: ..." / "Next: ..., set 3"; last set of an exercise -> next exercise's first set; last set of the workout -> "Last set done"), +15s / Skip effects on the end time, "should alert" decision (foreground vs background, setting off, permission denied).
- Settings round-trip for the new field.
(The service and notifications are verified on the emulator.)

## 4. Verification and report
Build + unit tests, real results, do not commit. Report: FGS type + permission and why, channels, permission flow, files, test counts.

## 5. Owner emulator checklist
1. Start a workout, tick a set: allow notifications when asked. Lock the screen: the notification counts down; at 0 the emulator vibrates/alerts "Rest over".
2. Switch to another app during rest: same; tap the notification -> back in the workout, same session.
3. +15s and Skip from the notification: the in-app timer matches.
4. In the foreground: no notification alert on top of the in-app vibration.
5. Finish / discard: notification gone. Settings switch off: no notification at all.
6. Deny the permission (fresh install or reset permissions): workout still works; Settings shows "Notifications off".
