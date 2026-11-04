# rest-notification report

Spec: `docs/rest-notification-spec.md` (the command named `docs/rest-notification.md`, which does not exist). Not committed. No schema change, no new dependency (`androidx.core` was already present), `ClaudeAiClient.kt` and `local.properties` untouched.

## Verify (real output)
`.\gradlew.bat assembleDebug testDebugUnitTest` -> `BUILD SUCCESSFUL`. **477 tests, 0 failures, 0 errors** (466 before). New: `RestNotificationLogicTest` 10, plus 1 in `SettingsRepositoryTest` (now 7). The merged debug manifest contains the service and the `SPECIAL_USE` permission.

## Foreground service type and permissions (checked against developer.android.com/develop/background-work/services/fgs/service-types)
- **Type `specialUse`**, permissions `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_SPECIAL_USE`, with `<property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE" android:value="Workout rest timer"/>`. The page lists no runtime prerequisite and no timeout for it.
- Why not the others: `shortService` is limited to about 3 minutes (rests can be 10); `health` needs sensor/Health runtime permissions; `dataSync`, `mediaPlayback`, etc. describe other work. `specialUse` is the documented catch-all.
- Play review would need the use case declared in the Play Console (policy > App content) and the subtype text justified. This is a sideloaded FYP app, so it is not an issue now.
- The service is only started when the user ticks a set (app visible), so the background-start restriction does not apply. `startForeground` is called on every `onStartCommand`.
- `POST_NOTIFICATIONS` is declared and requested at runtime (API 33+).

## Design
- **Single source of truth:** the ViewModel's `RestTimerState` still decides the end time. It publishes a `RestSnapshot` to an app-owned `RestTimerHolder` (in `AutoFitApplication`). The service only mirrors the holder. +15s / Skip on the notification change the holder; the ViewModel collects it and adopts the new end time or cancels (an early null = Skip; a null at the natural end is ignored). There is no second timer.
- **Process/UI gone:** the end time lives in the holder, so the service keeps the countdown correct, posts the alert and stops even if the ViewModel is cleared. The ViewModel's `onCleared` deliberately does not clear it. Finish, discard and leave all go through `cancelRest()`, which clears the holder, so the service stops and notifications go.
- **No duplicate vibration:** at the natural end the ViewModel vibrates only if `willAlertInBackground()` is false (that is, foreground, setting off, or notifications blocked). The service posts "Rest over" only when `shouldPostRestOverAlert(foreground, settingOn, allowed)` is true.
- **Foreground tracking:** `AppForeground` counts started activities with `ActivityLifecycleCallbacks` (the process-lifecycle library would be a new dependency). Coming to the foreground cancels the "Rest over" alert; ticking the next set also cancels it, and starting a new rest replaces it.

## Channels
- **Rest timer** (`IMPORTANCE_LOW`, no sound, no vibration): the ongoing countdown with a chronometer (`setUsesChronometer`, `setChronometerCountDown`, `setWhen(endsAt)`), text "Next: <exercise>, set <n>", actions "+15s" and "Skip", tap opens `MainActivity` with SINGLE_TOP | CLEAR_TOP (no new activity or session).
- **Rest over** (`IMPORTANCE_HIGH`, vibration pattern, default sound): "Rest over" / "Set 3 of <exercise>" (or "Last set done"), auto-cancel, tap opens the app.
- Both are created in `AutoFitApplication.onCreate`.

## Permission flow
On the first rest of the install, if the setting is on, the system blocks notifications and the permission can be requested (API 33+), `WorkoutViewModel` marks `notificationPermissionAsked` and the screen launches the system dialog (never at app start). One dialog per install. If it is denied, nothing starts and everything works in-app. After a grant, the rest in progress starts mirroring. Settings shows the "Rest timer notifications" switch (default on); with it on and notifications blocked it shows "Notifications off" and a button that opens the app's system notification settings (re-checked on resume). Off = no service, in-app only.

## Files
New: `domain/workout/RestNotificationLogic.kt`, `presentation/workout/rest/` (`RestNotifier`, `AndroidRestNotifier`, `RestNotifications`, `RestTimerService`, `AppForeground`), `res/drawable/ic_stat_rest.xml`, `RestNotificationLogicTest`.
Changed: `AndroidManifest.xml`, `AutoFitConstants` (`REST_NOTIFICATION_ADD_SEC` = 15), `AppSettings` / `SettingsRepository` / `SharedPreferencesSettingsRepository`, `AutoFitApplication`, `AutoFitNavHost`, `WorkoutViewModel`, `WorkoutScreen`, `SettingsScreen`, `SettingsRepositoryTest`.

## Choices beyond the spec
- The notification title is the static "Rest"; the live countdown is the system chronometer. A title cannot contain a self-updating "1:23" without per-second updates, which the spec rules out. `restTitle()` ("Rest: 1:23") exists, is tested and is used as the ticker/accessibility text.
- The alert body names the NEXT set ("Set 3 of Barbell Bench Press"), matching the "Next:" line.
- `notificationPermissionAsked` lives in `AppSettings` as bookkeeping.
- If the system refuses to start the service, the holder is cleared and the in-app timer carries on alone.

## Could not verify
Everything on the owner emulator checklist: the lock-screen countdown, the "Rest over" vibration/alert, tapping the notification into the same session, +15s and Skip syncing with the in-app timer, no double vibration in the foreground, notification removal on finish/discard, the Settings switch, and the denied-permission path. The service, notifications and permission dialog have not been run on a device or emulator. The `ic_stat_rest` glyph was drawn by hand and not seen.
