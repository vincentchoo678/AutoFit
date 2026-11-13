# Report: release-docs (13 Nov 2026)

Not committed. No schema change.

## Changes
- `app/build.gradle.kts`: `versionName = "1.0.0"` (versionCode 1). `release`: R8 (`optimization { enable = true }`), `isShrinkResources = true`, `proguard-android-optimize.txt` + `proguard-rules.pro`. Optional signing: `storeFile`, `storePassword`, `keyAlias`, `keyPassword` read from `local.properties` or environment variables; the signing config is created and used only if all four exist, otherwise the release APK is unsigned. Values are never printed.
- `app/proguard-rules.pro` (new), keep rules added:
  1. kotlinx.serialization: `@Serializable` classes, `$$serializer`, `Companion`/`serializer()` members, attributes (AI DTOs, saved-routine JSON, session-flex store).
  2. Room: `com.autofit.data.local.**`, `RoomDatabase` subclasses, `@Entity`, `@Dao` (safety net on top of Room's consumer rules).
  3. `com.autofit.BuildConfig`.
  4. `-dontwarn` for Health Connect, OkHttp platform classes, BouncyCastle, Conscrypt, OpenJSSE.
- `.gitignore`: `*.jks`, `*.keystore`.
- `README.md` (new, root) and `docs/user-guide.md` (new, screenshot placeholders).
- `presentation/history/HistoryScreen.kt`: `itemsIndexed` replaced by `items(key, contentType)`; keys `"m-<yyyy-MM>"` / `"w-<id>"`, content types `"month"` / `"workout"`. Nothing else changed.

## Verification (real output, filtered)
- `assembleDebug`, `assembleRelease`, `testDebugUnitTest`, `assembleDebugAndroidTest`: BUILD SUCCESSFUL. `assembleRelease` needed no extra keep rules or R8 `-dontwarn` beyond those listed.
- Unit tests: 1,039 tests, 0 failures, 0 errors, 0 skipped.
- Instrumented (emulator-5554, debug + androidTest APK via `adb install -r` + `am instrument`, no `connected*` task): OK (93 tests).
- APK sizes: debug 22.60 MB, release (unsigned) 2.54 MB.
- `git ls-files` has no `local.properties`, `*.jks` or `*.keystore`.

## Choices beyond the spec
- README signing section documents both manual signing (keytool, zipalign, apksigner) and Gradle signing via `local.properties` or environment variables.
- Spec section 2 says to link PROJECT_STATE "section 7" for limitations; section 7 is "Measured facts" and limitations are section 8, so the README links section 8.
- Keep rules are broader than strictly needed (whole `data.local` package, all `@Serializable` classes) to favour safety over the last bytes of APK size.

## Not verified
- The release APK was built but never run (it must not be installed on the main emulator). Whether R8 breaks anything at runtime (AI JSON parsing, Room, Health Connect) is the owner's checklist item 1 on a second AVD.
- The History janky-frame improvement is not re-measured; that is owner checklist item 2 (`scripts/perf-check.ps1` against the release install).
- Signing was not exercised (no signing values present); only the unsigned path was built.
- README and user guide content was written from CLAUDE.md, PROJECT_STATE and the screen code; the README setup should be tried from a clean clone (owner checklist item 3). The "Debug" section of Settings is described as holding the AI usage export, based on the earlier nfr-release work.
