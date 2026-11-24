# Report: google-signin

stacked on: master (3462e30)
Branch: `spec/google-signin`. Status: **review (ship card printed)**: every gate green on the final commit 17f034f; review round 2 findings fixed (see §6-§7).
Spec: `docs/google-signin-spec.md` + "Addendum (owner, 24 Nov)" (A1 Email/Password, A2 email verification, A3 package and tooling,
A4 debug gate, A5 password re-auth). Plan-review: yes; the owner said "go" on 24 Nov with Q1 A, Q2 yes, Q3 yes, Q4 yes and added
A2 (email verification required).

## 0. Owner decisions (answered 24 Nov)

- Q1 Email/Password not in the original spec -> **A**: built from the plan; written into the spec as the addendum (25d1a90).
- Q2 Package switch to `com.autofitmy` -> **yes**; `scripts\backup-real.ps1` stays on `com.autofit`.
- Q3 Debug "continue as test user" on the Sign-in screen + Settings switches -> **yes**.
- Q4 Password re-auth dialog before Delete account -> **yes**.
- Added by the owner: email verification REQUIRED for Email/Password accounts (Verify your email screen; gate VERIFY_EMAIL).

## 1. What I checked first (spec §0 "plan first")

- App start: `AutoFitNavHost` starts at `GATE`, which waits for the profile and goes to profile setup (first run) or Today.
- Small settings: SharedPreferences stores in `data/settings/`.
- Backup: `backup_rules.xml` and `data_extraction_rules.xml` exclude `domain="sharedpref" path="."` from cloud backup, so the Firebase
  session (stored in SharedPreferences) is excluded too. No rule change. Not confirmed on a device: no real account signed in on
  AutoFit_Fresh, so Firebase never wrote its store file there (only `debug_fake_auth.xml` and the existing `autofit_*` files exist).
- AI call sites (read only, nothing changed): `ClaudeAiClient`, `ClaudeSwapAiService`, `CloudAiRepositoryImpl`. The gate is in front of
  the whole app, so every AI call comes after sign-in. `AuthRepository.idToken()` is ready for the api-proxy spec.
- `app/google-services.json`: present, package `com.autofitmy`, web OAuth client present, gitignored (not committed).

## 2. Dependencies and the AGP 9 check

| Dependency | Version | Note |
|---|---|---|
| Google Services Gradle plugin | 4.6.0 | **Works with AGP 9.3.3 built-in Kotlin**: generates `default_web_client_id`, `google_app_id`, `project_id` etc. |
| Firebase BoM / firebase-auth | 34.19.0 / 24.2.0 | BoM 35.x (auth 25.0.0) has Kotlin metadata 2.4.0; the built-in Kotlin 2.2 compiler reads up to 2.3, so the build failed. 34.19.0 is the newest that compiles. |
| androidx.credentials (+ play-services-auth) | 1.6.0 | newest stable (1.7.0 is alpha) |
| googleid | 1.2.0 | 1.2.1 has Kotlin metadata 2.4.0 (same reason) |

No existing dependency was downgraded or changed. firebase-auth 24.2.0 has no password-policy exception class, so the server's
`PASSWORD_DOES_NOT_MEET_REQUIREMENTS` is detected from the error message as a fallback (`FirebaseAuthErrorMapper`).

## 3. Gate flow

```
App start
  └─ AuthGateHost (MainActivity, in front of the whole app shell)
       ├─ SignedOut ............................ Sign in  ──(Create account)──> Create account
       │                                           │  Continue with Google / email+password / Forgot password
       │                                           │  [debug] continue as test user
       ├─ SignedIn, password account, unverified  Verify your email (Resend 60 s, I've verified, Sign out)
       └─ SignedIn (Google, or verified email) . AutoFitNavHost
                                                    └─ GATE: decideStart(auth, hasProfile)
                                                         ├─ no profile -> Profile setup (first run)
                                                         └─ profile    -> Today
Profile > Account: Sign out -> SignedOut (local data stays). Delete account -> SignedOut (+ erase only if ticked).
```

## 4. Changes (files)

- Gradle: `gradle/libs.versions.toml`, `build.gradle.kts`, `app/build.gradle.kts` (plugin, deps, `applicationId = "com.autofitmy"`,
  namespace unchanged). Manifest: `ACCESS_NETWORK_STATE` (offline check before the account picker).
- Domain `domain/auth/`: `AuthModels.kt` (AuthUser, AuthState, AuthError, AuthResult), `AuthRepository.kt` (port + `LocalDataEraser`),
  `AuthGate.kt` (`authGate`, `decideStart`), `PasswordPolicy.kt`. Constants in `AutoFitConstants` (`PASSWORD_MIN_LENGTH = 8`,
  `PASSWORD_REQUIRES_DIGIT`, `EMAIL_VERIFY_RESEND_COOLDOWN_SECONDS = 60`).
- Data `data/auth/`: `FirebaseAuthRepository` (StateFlow updated by the listener and by reload; clears Credential Manager state on
  sign-out/delete), `FirebaseAuthErrorMapper`, `GoogleSignInLauncher` (+ testable `firstGoogleIdToken`), `FakeAuthRepository.kt`
  (FakeAuthSwitch, InMemory/SharedPreferences switch, `DebugSwitchingAuthRepository`), `AndroidLocalDataEraser`. Wiring in
  `AutoFitApplication` (`fakeAuthSwitch` null in release).
- Presentation `presentation/auth/`: `AuthScreens.kt` (AuthGateHost, Sign in, Create account, Verify your email), `AccountSection.kt`,
  `AuthViewModel`, `VerifyEmailViewModel`, `AccountViewModel`, `AuthErrorText.kt`. `MainActivity` (gate), `AutoFitNavHost` (Account
  section in Profile, debug switches in Settings, GATE uses `decideStart`), `ProfileHubScreen` (slot), `SettingsScreen` (slot),
  `settings/DebugAccountSection.kt`, `TestTags` (34 new ids).
- Tooling: `appId: com.autofitmy` in all 25 Maestro flow files; `maestro/common/launch-today.yaml` passes the gate (Verify -> Sign
  out; Sign in -> debug test user); `fresh-test.ps1` (`com.autofitmy.test` runner), `monkey-check.ps1`, `perf-check.ps1`
  (`com.autofitmy/com.autofit.MainActivity`), `release-smoke.ps1`; `.claude/agents/maestro-tester.md` appId. `backup-real.ps1` unchanged.
- Docs: spec addendum, `docs/reports/security-audit.md` (update 24 Nov, rows G1-G9), `docs/report/design-changes.md` §34, ch5 note.

## 5. What Firebase holds

uid, email, display name, photo URL, sign-in provider, email-verified flag and, for Email/Password accounts, Firebase's own password
hash. No workout, readiness, heart-rate, measurement or routine data; signing in uploads nothing (no Firestore/Storage dependency).

## 6. Gate output (real)

1. Build + unit (final, after review round 2): `assembleDebug testDebugUnitTest` green. **1697 tests, 0 failures** (baseline 1606,
   **+91**). After round 1 (523b3fa): 1696; before the fixes (4e93313): 1671 (+65).
2. Failing tests first (8048650): `27 tests completed, 26 failed` (`kotlin.NotImplementedError`); the one passing test was the rule-text constant.
3. androidTest via fresh-test on AutoFit_Fresh: `SignInFlowTest` **OK (5 tests)** (`docs/reports/test-runs/2026-11-24_1228-SignInFlowTest.txt`),
   `AccountSectionTest` **OK (3 tests)** (`2026-11-24_1228-AccountSectionTest.txt`).
4. Maestro `maestro/google-signin.yaml`: **PASS** (after the fixes, 12:29). The maestro-tester's first runs failed on two real app
   issues, both fixed: dialog test tags were not exposed to Maestro (dialogs are separate windows; `dialogTag` in AccountSection), and
   the Resend countdown is only shown on a first open of the screen (the flow restarts the app before that check).
5. Smoke: `regression.ps1 -Quick` on 4e93313: build PASS, unit PASS (1671), Maestro **11 of 12** (`docs/reports/test-runs/maestro-2026-11-24_1126.xml`).
   The failure, `smoke-beginner-no-jargon` ("Element not found: nav_today"), was Edit profile staying open after Save, a screen this
   spec does not change; **re-run on 523b3fa: PASS** -> flaky. `smoke-today` PASS on 523b3fa.
5b. **Final commit 17f034f**: `regression.ps1 -Quick` -> `Unit tests: PASS (1697)`, `Maestro: PASS (12 flows)`, `REGRESSION: PASS`
   (`docs/reports/test-runs/maestro-2026-11-24_1245.xml`); then fresh-test `SignInFlowTest` OK (5 tests), `AccountSectionTest`
   OK (3 tests), and `maestro/google-signin.yaml` PASS.
6. Docs: spec addendum, security audit update, design-changes §34, ch5 note.

Device note: the package switch made `com.autofitmy` a new, empty app on AutoFit_Fresh. To keep the smoke flows' state (profile,
routines, history), the test data of the old `com.autofit` app (`autofit.db` + 4 `autofit_*` prefs) was copied into the new app with
`run-as` on AutoFit_Fresh only (11:01). Pixel_8 was never touched.

## 7. Review

Round 1 (spec-reviewer opus, pr-test-analyzer, silent-failure-hunter), all fixed in 523b3fa unless noted:
- must-fix: Google re-auth for Delete could get stuck silently -> `googleReauthFailed` clears the step and shows the message; Delete
  retries the Google flow (4 new AccountViewModel tests).
- must-fix: the report was still the plan -> this report, queue row, ch5 note.
- Busy stuck after rotation during the Google picker -> CancellationException resets busy (Sign in and Account).
- Auto-select removed (not in the spec); Credential Manager state cleared on sign-out and delete, so another Google account can be chosen.
- Security audit G4 corrected: Create account does reveal an existing email (owner's table); Sign in and Forgot password do not.
- Firebase's policy error message now shows on Create account (it was hidden behind the red rule line).
- `decideStart` now drives the real GATE.
- Wording per screen (`accountErrorText`): no "sign in" phrases on Verify/Account; wrong Google account and "Google not available"
  have their own messages (new AuthError WRONG_ACCOUNT, GOOGLE_UNAVAILABLE).
- A cancelled Firebase Task maps to a failure instead of silently cancelling the coroutine (screens stayed busy).
- Erase: if the system wipe refuses, the app deletes its databases, preferences and files itself and closes.
- Re-auth password in `remember`, not the saved-state Bundle; rule text built from the constants; ASCII digits only; `run` -> `launchBusy`.
- Tests added: DebugSwitchingAuthRepositoryTest (fake user never reaches the real account; no token), FirebaseMappingTest
  (Robolectric: exception type order, user mismatch, provider rule), GoogleFallbackTest, AccountSectionTest (instrumented), more
  AuthViewModel/AccountViewModel cases.
- maestro-tester agent instructions now say `appId com.autofitmy` (addendum A3).
- Not taken: logging Firebase `errorCode` in debug (the project rule is exception class only).

Round 2 (spec-reviewer opus on 523b3fa): all 12 round-1 items confirmed fixed; new findings fixed:
- should-fix: Delete's Google re-auth with GOOGLE_UNAVAILABLE gave "use your email" advice on Profile > Account -> own wording in
  `accountErrorText` (+ AuthErrorTextTest row, `AccountViewModelTest.recentLogin_googleUnavailable_noEmailAdvice`).
- should-fix: wording added beyond the A1 table now listed in §8 for the owner.
- should-fix: ch5 note numbers updated.
- note: GATE keeps the first-run rule for the (unreachable) SIGN_IN/VERIFY_EMAIL branches; erase fallback also clears
  `noBackupFilesDir` and is listed under §9; a full `regression.ps1 -Quick` re-run on the final commit (§6 item 5b).

## 8. Choices beyond the spec

- Firebase BoM 34.19.0 / googleid 1.2.0 (Kotlin metadata, §2).
- The gate is a wrapper in MainActivity (`AuthGateHost`), not NavHost routes: signing out anywhere lands on Sign in and signing in
  rebuilds the NavHost from GATE, with no back-stack handling.
- Verify your email: the cooldown starts when the screen opens (an email was just sent by Create account); a failed first send is not
  shown on Create account (Resend is there).
- Erase uses `ActivityManager.clearApplicationUserData()` (closes the app), with a manual fallback.
- The debug fake user's email-verified switch is in Settings > Demo mode (A4), and Verify -> Sign out is handled by `launch-today.yaml`.
- AutoFit_Fresh test data copied into the new package (§6 device note).
- **Wording added beyond the addendum A1 table (owner to approve or reject):** "That's a different Google account. Pick the one you
  signed in with." (Delete re-auth with another Google account) and "Google sign-in isn't available on this phone. Use your email
  instead." (no Google provider/account on the phone; the table would say "Sign-in didn't work. Try again.", which a retry cannot fix).
  On signed-in screens: "You're offline. Try again when you're connected.", "That password is wrong.", "That didn't work. Try again.",
  "Couldn't delete the account. Try again.", and "Google sign-in isn't available on this phone, so the account can't be confirmed. Try
  again later." If rejected, map them back to the table's texts in `AuthErrorText.kt`.

## 9. Could not verify

- A real Google sign-in and a real Email/Password sign-up, verification email, reset email and account deletion (need the owner's
  Google account, inbox and the debug SHA-1 in Firebase). Owner check: sign in once on AutoFit_Fresh with Google and with a test email.
- `FirebaseAuthRepository` network calls and the `reloadUser()` -> `observe()` update (only the fakes are tested).
- The erase fallback in `AndroidLocalDataEraser` (manual delete when the system wipe refuses): untested; the system wipe is the normal path.
- The Firebase session file name in SharedPreferences (needs a real sign-in) - backup exclusion covers all of sharedpref anyway.
- Monkey (`regression.ps1 -Full`): with nobody signed in, monkey may tap "Continue with Google" or the Privacy/Terms links (network,
  browser). Not run per spec; it runs only in the autopilot FINAL.

## 10. KMP rules

Domain stays pure Kotlin (`domain/auth` imports only Flow and AutoFitConstants); Firebase and Credential Manager are in `data/auth`
only; ViewModels depend on the domain port; the Activity hand-off is a lambda passed from MainActivity/NavHost.

## Pre-approved test edits

None on existing tests. (Wording assertions changed in this branch's own new tests during the review fixes:
`VerifyEmailViewModelTest.iveVerified_offline`, `AccountViewModelTest.delete_failed_neverErases`,
`AccountViewModelTest.recentLogin_wrongPassword_staysOnTheReauthStep`, for the new signed-in wording.)

## Write-up

Design-changes entry written: `docs/report/design-changes.md` §34 (summary row 34 to add after rows 29-33 on
`spec/design-changes-summary-29-33` are merged). Security audit: `docs/reports/security-audit.md`, "Update 24 Nov, google-signin" (G1-G9).

## Owner actions

1. Back up Pixel_8 real data with `scripts\backup-real.ps1` before installing this build there (new package; data does not move).
2. Try a real Google sign-in and an email sign-up on AutoFit_Fresh (verification email arrives, I've verified opens the app).
3. Restrict the Firebase Android API key (`google_api_key`) to package `com.autofitmy` + SHA-1 in Google Cloud console (audit G9).
4. Add the release keystore SHA-1 (and later Play App Signing SHA-1) in Firebase.
5. Supervisor: design change 34 (accounts) needs approval.

## 11. Follow-up 24 Nov afternoon: Maestro could not pass the gate / reach Profile (owner report)

Owner report: from the signed-out state `launch-today.yaml` never signed in (id `signin_debug_fake_user` not found), and with the
debug user signed in several flows failed on the Profile tab ("Element not found: Edit" / "Settings", `account_email` not visible).

Findings on AutoFit_Fresh (build c21936d):
- Signed out, the Sign-in screen exposes every id (`maestro hierarchy`: `signin_google` ... `signin_debug_fake_user` at
  [252,1723][828,1849], on screen). The root `testTagsAsResourceId` already covered these screens; the flag is now also set on the
  auth screens' own root (`AuthColumn`) so they never depend on where they are hosted. Whether the id was missing in the old build
  could not be confirmed (the root flag covered it there too).
- `launch-today.yaml` now detects the Sign-in screen by its intro line (always on screen), scrolls to the debug button, taps it by
  id and falls back to its text "Debug: continue as test user".
- Profile tab: once, right after a cold start, a tap on `nav_profile` (Maestro, and a direct `adb input tap`) left Today on screen;
  three later cold starts opened Profile normally, with Edit, the Account card and Settings all on screen (the Account card does not
  push them below the fold on 1080x2400). No app cause found (no crash; the bottom bar is hidden on the start gate, so a gate race is
  ruled out). The first reproduction came right after another Maestro session had been stopped on the same emulator, so a second
  driver may have been involved. Flow fix: new `maestro/common/open-profile.yaml` (tap, re-tap once if "Training profile" is not
  shown, then wait for it), used by every flow that opens Profile (9 files); `scrollUntilVisible "Settings"` before every Settings tap.
- Results from the signed-out state: `google-signin.yaml` PASS, `smoke-today.yaml` PASS. Full suite, one flow at a time, after one
  sign-out: beginner-red-hold, done-as-planned, google-signin, post-deload, smoke-beginner-no-jargon, smoke-checkin, smoke-history,
  smoke-plates, smoke-progress, smoke-readiness-matrix **all PASS (10 of 18)**; the run was then stopped by Claude Code for low
  system memory. **Not run:** smoke-rotation, smoke-routine-editor, smoke-settings, smoke-swap-offline, smoke-today (passed
  separately above), smoke-workout-log-finish, ui-polish-v2, why-this-weight.
- Remaining 7, 24 Nov 17:10-18:12, one foreground `maestro test` per flow, after a fresh sign-out (Sign-in screen confirmed; only
  the idle Maestro MCP server was running, no other Maestro run): smoke-rotation **PASS** (signed in via `signin_debug_fake_user`),
  smoke-routine-editor **PASS** (warning only: optional "Keep current routine" not shown), smoke-settings **PASS**,
  smoke-swap-offline **PASS**, smoke-workout-log-finish **PASS**, ui-polish-v2 **PASS**, why-this-weight **PASS**.
- **All 18 flows pass** on c21936d from the signed-out state (10 in the first run + smoke-today separately + these 7).
- Unit tests 1697 green on c21936d.
