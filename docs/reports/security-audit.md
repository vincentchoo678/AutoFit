# Security audit

Checked on 13 Nov 2026 against the working tree. Evidence is a file:line or the command used.

| Area | Check | Result | Evidence | Action |
|---|---|---|---|---|
| Secrets | `local.properties`, `*.jks`, `*.keystore`, `docs/private/` not tracked | Pass | `git ls-files` lists none; ignored by `.gitignore:15` and `:18` | none |
| Secrets | No real key in tracked files | Pass | `git grep -E "sk-ant-[A-Za-z0-9_-]{20,}"` matched 0 lines. Files containing the text `sk-ant`: `app/build.gradle.kts`, `ClaudeAiClient.kt`, two docs. All are the placeholder `sk-ant-...` in comments | none |
| Secrets | API key inside the APK | **Known risk (accepted FYP trade-off)** | `BuildConfig.CLAUDE_API_KEY` (`app/build.gradle.kts:36`). The key IS extractable from the APK by anyone who has the APK | Mitigations: Console spend limit on the key, rotate the key after demos, future backend proxy |
| Logging | Every `Log.*` call | Pass | Only `Log.w`: `ClaudeAiClient.kt:74` (default `log` lambda), `CloudAiRepositoryImpl.kt:27` (`BuildConfig.DEBUG` only), `MasterExerciseSeeder.kt:15` | none |
| Logging | Injectable `log` lambdas | Pass | `ClaudeAiClient` logs: schema-too-complex notice, `HTTP <code>: <API error message>`, `AI request failed: <class>: <message>`. `CloudAiRepositoryImpl` logs the repair note (names of broken rules, DEBUG only) | none |
| Logging | Key, headers, request body, free text, health values never logged | Pass | No call prints the request, `apiKey` or headers; `apiKey_neverAppearsInTheBody` covers the body | none |
| Logging | AI diagnostics are DEBUG-only | Pass | `debugLogError` (`ClaudeAiClient.kt:221-222`) and `debugLogSuccess` (`:233-234`) return unless `BuildConfig.DEBUG`; the usage CSV is only created when `BuildConfig.DEBUG` (`AutoFitApplication.kt:161`) | none |
| Logging | Observation | The non-debug `HTTP <code>: <API error message>` line also logs in release. It is the API's error text, with no request data | `ClaudeAiClient.kt` failure branch | Owner decides whether to gate it |
| Network | HTTPS only | Pass | No `usesCleartextTraffic` and no `networkSecurityConfig` in `AndroidManifest.xml`; the only URL is `https://api.anthropic.com/v1/messages` | none |
| Network | Timeouts set | Pass | connect 15 s, write 30 s, read 90 s, call 120 s (`ClaudeAiClient.kt:63-69`) | none |
| Manifest | Components | Pass | `.MainActivity` exported=true (launcher, and the Health Connect rationale intent). `ViewPermissionUsageActivity` alias exported=true but guarded by `android.permission.START_VIEW_PERMISSION_USAGE` (Health Connect needs it). `RestTimerService` exported=false. No receivers, no providers in main. Debug adds one non-exported FileProvider in `src/debug` | none |
| Manifest | Permissions | Pass | INTERNET (AI calls), VIBRATE (rest timer), POST_NOTIFICATIONS (rest timer, asked lazily), FOREGROUND_SERVICE and `_SPECIAL_USE` (rest timer), `health.READ_RESTING_HEART_RATE` (readiness, optional). `health.WRITE_RESTING_HEART_RATE` is only in `app/src/debug/AndroidManifest.xml` | none |
| Backup | Cloud backup of biometric data | **Fixed** | Was: `allowBackup="true"` with the template rules, so the database and preferences went to Google backup. Now `data_extraction_rules.xml` (API 31+) and `backup_rules.xml` (API 26-30) exclude `database` and `sharedpref` from cloud backup; `<device-transfer>` still allows direct phone-to-phone | `allowBackup="true"` kept |
| Data at rest | Room encryption | Not encrypted | Relies on Android file-based encryption and the app sandbox | Future work: SQLCipher |
| Lint | Security-category errors | None | `lintDebug`: 2 errors, 100 warnings, 1 hint. Errors: `FlowOperatorInvokedInComposition` (Correctness) `MainActivity.kt:38`; `ByteOrderMark` (Internationalization) `StrongCsvParser.kt:46` | Not fixed; owner decides |
| AI | Fail-closed name guardrail | Pass | `CloudAiRepositoryRepairTest`: `aHallucinatedName_isNeverRetried`, `aRealExerciseTheUserCannotDo_isNeverRetried` | none |
| AI | Structure checks | Pass | `RoutineStructureTest`; `CloudAiRepositoryRepairTest`: `sixDaysThenFour_isRepairedInTwoCalls`, `bothAnswersWrong_isInvalidRoutineStructure_afterExactlyTwoCalls` | none |
| AI | Schema-enforced output | Pass | `RoutineSchemaTest`: `everyField_isRequired_...`, `everyObject_hasAdditionalPropertiesFalse`, `outputConfig_hasTheDocumentedShape`; `ClaudeAiClientTest`: `malformedJson_...`, `refusal_...`, `maxTokens_...` | none |
| AI | No free text, custom names or health data in payloads | Pass | `neverCarriesHeartRateOrMeasurements_orFreeText`, `recentWorkouts_doNotLeakCustomNames`, `customExercises_areInNeitherList` | none |
| AI | Pruned history | Pass | `NfrTokenBudgetTest` (about 305 tokens for two full workouts); the only history read for the AI is `getRecentCompletedWorkouts(limit = 2)` | none |
