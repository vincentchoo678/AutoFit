# AutoFit

AutoFit is an Android app that plans a weekly strength routine for you and then adjusts every session to how recovered you are.
Progressive overload, readiness flags (Green / Yellow / Red) and all load maths run on the phone, offline.
A cloud AI (Claude) is used only to generate routines, suggest exercise swaps and, when enabled, propose an easier routine structure. It never sees or returns weights.

Final Year Project, version 1.0.0. Training rules: [`docs/training-principles.md`](docs/training-principles.md). Project handoff: [`docs/PROJECT_STATE.md`](docs/PROJECT_STATE.md).

## Features
- Profile setup (experience, goal, days per week, Gym or Home with equipment, age, gender, daily activity).
- AI routine generation, plus a manual routine builder and editor, a routines library and duplicate.
- Automatic readiness (Green / Yellow / Red) from resting heart rate (Health Connect, optional) and RIR or an Easy / Good / Hard tap.
- Progressive overload per exercise (weights snap to the plates you own), warm-up sets, plate calculator, rest timers and notification.
- Exercise swaps: local candidates, cache-first, AI picks one, validated against the master exercise list.
- Cardio as duration, distance and effort; excluded from all strength maths.
- History, calendar, PRs, estimated 1RM charts, body measurements, edit finished workouts.
- Strong CSV import, light and dark theme.

## Architecture
Clean Architecture + MVVM + Repository, manual DI in `AutoFitApplication`.

| Layer | Contents | Depends on |
|---|---|---|
| `domain/` | Pure Kotlin: models, use cases, repository interfaces, validators | nothing Android |
| `data/` | Room, repository implementations, mappers, Health Connect, AI client and DTOs | domain |
| `presentation/` | Compose screens and ViewModels exposing `StateFlow<UiState>` | domain interfaces |

**Hybrid boundary.** Local Kotlin (works offline): overload maths, readiness, RIR evaluation, RHR baseline, fatigue streaks.
Cloud AI: routine generation, swap suggestions, adherence-based routine revision (structure only).
The AI never does arithmetic, load prescription, readiness or deloads. Its output is parsed into fixed DTOs and every exercise name is checked against the Room master list (fail-closed).
Payloads are pruned per job (for example the last two completed workouts, compressed). All tunable numbers live in `domain/common/AutoFitConstants.kt`.

## Requirements
- Android Studio with Android Gradle Plugin 9 support (current stable), JDK 17.
- Android 8.0 or newer (API 26; Health Connect's minimum).
- Health Connect is optional. Without it, readiness uses RIR only.
- For routine generation and swaps: the AutoFit API proxy (`backend/proxy/`, a Cloudflare Worker that holds the Claude API key), or for
  local testing a Claude API key of your own (the rest of the app works without either).

## Setup
1. Clone the repository and open it in Android Studio.
2. AI calls go to the proxy at `https://api.autofitmy.com` with the signed-in user's Firebase ID token; the proxy holds the key, so
   release builds contain no Claude API key. Deploying the proxy: `backend/proxy/README.md`.
3. Optional, debug builds only: to call Anthropic directly with your own key, create `local.properties` in the project root (it is
   gitignored and must never be committed) and add:
   ```
   CLAUDE_API_KEY=your-key-here
   USE_DIRECT_KEY=true
   ```
   The key is then compiled into the DEBUG APK only, so set a monthly spending limit on it in the Anthropic Console and never share
   that APK. `AI_BASE_URL=...` in the same file points the app at another proxy. Android Studio adds `sdk.dir` there itself.

## Build and test
Windows, from the project root:

```
.\gradlew.bat assembleDebug
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleRelease
```

Instrumented tests (emulator or device running). **Do not use `connectedDebugAndroidTest` or any Gradle `connected*` task: it uninstalls the app and wipes its data.**

```
.\gradlew.bat assembleDebug assembleDebugAndroidTest
adb install -r app\build\outputs\apk\debug\app-debug.apk
adb install -r app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk
adb shell am instrument -w com.autofit.test/androidx.test.runner.AndroidJUnitRunner
```

`adb` lives in `%LOCALAPPDATA%\Android\Sdk\platform-tools` if it is not on your PATH.

## Installing the APK
- Debug: `adb install -r app\build\outputs\apk\debug\app-debug.apk` (keeps existing data), or Run from Android Studio.
- Release: `app\build\outputs\apk\release\`. Without signing values it is **unsigned** and will not install until signed.

### Signing a release build
Either sign the unsigned APK by hand:
```
keytool -genkeypair -v -keystore autofit-release.jks -alias autofit -keyalg RSA -keysize 2048 -validity 10000
zipalign -p -f 4 app-release-unsigned.apk app-release-aligned.apk
apksigner sign --ks autofit-release.jks --out app-release.apk app-release-aligned.apk
```
or let Gradle sign it: put `storeFile`, `storePassword`, `keyAlias` and `keyPassword` in `local.properties` (or as environment variables of the same names) and run `assembleRelease`.
`zipalign` and `apksigner` are in `Sdk\build-tools\<version>`. Keystores (`*.jks`, `*.keystore`) are gitignored; never commit one.
A release APK has a different signature from a debug install of the same package, so install it on a separate emulator, not over a debug install.

## Demo data (debug builds only)
On the Readiness screen, the "Demo tools (debug build)" card seeds 7 days of resting heart rate at 60 bpm plus today's value into Health Connect, so Green, Yellow and Red can be shown without a wearable. It asks for Health Connect write permission on first use and has a clear button. Settings has a "Debug" section with the AI usage export. None of this exists in release builds.

## Known limitations
See [`docs/PROJECT_STATE.md`](docs/PROJECT_STATE.md), section 8 "Known gaps and limitations" (key inside the APK, Health Connect verified with seeded data only, rep-based bodyweight progression, one emulator for instrumented tests, and others).
Release (R8) behaviour has to be smoke-tested on a device before relying on it.

## Use of generative AI
Generative AI was used in building this project, in four ways:
1. **In the app:** the Claude API generates routines, suggests exercise swaps and can propose easier routine structures. All of its output is validated locally and it has no role in load or readiness calculations.
2. **Design:** feature specs (`docs/*-spec.md`), prompts and reviews were drafted in Claude chat conversations with the owner.
3. **Implementation:** Claude Code implemented each spec (code, tests and a report in `docs/reports/`), following the contract in `CLAUDE.md`. It did not commit; the owner did.
4. **Owner review and testing:** the owner reviewed the changes, ran the tests and checked behaviour on the emulator, and made the design decisions recorded in `CLAUDE.md` and `PROJECT_STATE.md`.
