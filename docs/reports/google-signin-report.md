# Report: google-signin

stacked on: master (3462e30)
Status: **PLAN, waiting for the owner's "go"** (queue row `plan-review: yes`). Nothing is built yet.
Preflight 24 Nov 10:24: `PREFLIGHT: PASS` (git clean on master, baseline assembleDebug + testDebugUnitTest green; run with
`-NoDevice` because no emulator was running. 10:28: AutoFit_Fresh running alone, preflight device check PASS).

## 0. Owner decisions needed before "go"

**Q1. Email/Password is not in the spec.** `docs/google-signin-spec.md` (last changed in 293801e) covers Google only, and its §6 is
"Verification and report". The queue gate talks about "Email/Password ON, enumeration protection ON, password policy and templates
(google-signin-spec §6)", so a newer spec version was probably never saved to the repo. The owner's chat message on 24 Nov adds:
password policy min 8 characters + at least one number, rule shown under the password field on **Create account**, policy error
mapped to a plain message. Options:
- **A (recommended):** build the Google flow from the spec PLUS the Email/Password part in §2.2 of this plan (Sign in, Create
  account, Forgot password, the error table). The plan becomes the source for that part; I add it to the spec as a dated
  "Addendum (owner, 24 Nov)" so the reviewer checks against it.
- B: the owner saves the newer spec to `docs/google-signin-spec.md` first, then says "go".
- C: Google only now; Email/Password becomes its own spec later.

**Q2. Package name switch (`com.autofit` -> `com.autofitmy`, spec D1).** There is no in-app AutoFit backup/restore (only the Strong
CSV import). After this ships, the debug app on any emulator is a NEW, empty app; the Pixel_8 real data stays in the old
`com.autofit` app and does **not** move over. The owner should run `scripts\backup-real.ps1` (I never touch Pixel_8) before
installing the new build there. I will also update the package name in everything that targets the app (list in §3, part 7)
except `scripts\backup-real.ps1`, which I leave on `com.autofit` until the owner says so, because it guards the real data.
OK? (Alternative: keep `com.autofit` for now; then the Firebase Android app must be registered again under `com.autofit`.)

**Q3. How tests and Maestro get past the gate.** The spec asks for a debug "AuthGate: fake signed-in user" switch. The gate sits in
front of Settings, so a switch only in Settings cannot be reached from a fresh install. Proposal: in DEBUG builds only, the Sign-in
screen shows a small "Debug: continue as test user" text button (TestTag `signin_debug_fake_user`) that turns on the fake user
(saved in prefs); Settings > Demo mode gets the matching switch to turn it off again. `maestro/common/launch-today.yaml` taps it
when visible (`runFlow: when: visible`), so the existing 25 flows need no other change. Release builds never show it
(`BuildConfig.DEBUG`). OK?

**Q4. Delete account for Email/Password users.** Firebase may ask for a recent login. Google users re-run the Google flow (spec);
password users get a "Confirm your password" dialog, then delete. OK?

## 1. What I checked (spec §0 "plan first")

- App start: `AutoFitNavHost` starts at `AutoFitRoutes.GATE` (line 293); the gate (line 508) waits for the profile and goes to
  `PROFILE` (first run) or `TODAY`. The sign-in check goes in front of that decision: SignedOut -> `SIGN_IN`; SignedIn -> the
  existing profile decision, unchanged.
- Small settings: SharedPreferences stores in `data/settings/` (`SharedPreferencesSettingsRepository` etc.).
- Backup: `backup_rules.xml` and `data_extraction_rules.xml` already exclude `domain="sharedpref" path="."` from cloud backup.
  The Firebase Auth session lives in SharedPreferences (`com.google.firebase.auth.api.Store...`), so it is already excluded. No
  new rule needed; I will confirm the file name on the emulator after the first sign-in and note it in this report.
- AI call sites (read only, nothing in `data/ai/` changes): `ClaudeAiClient` / `ClaudeSwapAiService` / `CloudAiRepositoryImpl`,
  wired in `AutoFitApplication`. Sign-in happens before the app shell, so every AI call already comes after sign-in. The proxy
  spec (api-proxy) will use `AuthRepository.idToken()`; this spec only provides it.
- `app/google-services.json` is present, `package_name` = `com.autofitmy`, it has a web OAuth client (client_type 3), and it is in
  `.gitignore`.
- AGP 9.3.3, Kotlin 2.2.10, compileSdk 37. Existing instrumented tests use `createComposeRule()` on single screens (none starts
  `MainActivity`), so the gate does not break them.

## 2. Behaviour to build

### 2.1 Google (from the spec, unchanged)
Gate, Sign-in screen (logo, one line, Continue with Google, Privacy/Terms links), Credential Manager `GetGoogleIdOption`
(authorized accounts first, then all) -> fallback `GetSignInWithGoogleOption` -> Firebase `signInWithCredential`. Errors: cancelled
= no message; offline = "You're offline. Connect once to sign in."; other = "Sign-in didn't work. Try again." Debug log: exception
class only. Profile hub "Account": name, email, Sign out (confirm), Delete account (confirm, "Erase data on this phone" unchecked).

### 2.2 Email/Password (Q1 option A; owner chat 24 Nov)
- Sign-in screen also gets Email + Password fields, "Sign in", "Forgot password?" and "Create account".
- **Create account** screen: Email, Password, and under the password field, always visible:
  **"At least 8 characters, including a number."** The button stays enabled; on tap a local check (same rule) shows the line in
  the error colour before any network call. Firebase stays the authority: its policy error maps to the same plain message.
- Forgot password: `sendPasswordResetEmail`; with enumeration protection ON the reply is always
  "If an account exists for that email, we sent a reset link." (never says whether the email exists).
- Error table (domain `AuthError` -> text in `presentation/auth/AuthErrorText.kt`, like `ReasonText.kt`):

| Cause (Firebase) | AuthError | Message |
|---|---|---|
| password policy / weak password (`ERROR_WEAK_PASSWORD`, `PASSWORD_DOES_NOT_MEET_REQUIREMENTS`) | `WEAK_PASSWORD` | "Use at least 8 characters, including a number." |
| email already used (`ERROR_EMAIL_ALREADY_IN_USE`, create only) | `EMAIL_IN_USE` | "An account with this email already exists. Sign in instead." |
| wrong email or password (`ERROR_INVALID_CREDENTIAL`, `INVALID_LOGIN_CREDENTIALS`, wrong password, user not found) | `INVALID_CREDENTIALS` | "Email or password is wrong." |
| badly formed email (`ERROR_INVALID_EMAIL`) | `INVALID_EMAIL` | "Enter a valid email address." |
| too many attempts (`ERROR_TOO_MANY_REQUESTS`) | `TOO_MANY_ATTEMPTS` | "Too many tries. Wait a minute and try again." |
| no network (`FirebaseNetworkException`) | `OFFLINE` | "You're offline. Connect once to sign in." |
| recent login needed (`ERROR_REQUIRES_RECENT_LOGIN`) | `RECENT_LOGIN_REQUIRED` | (no text: triggers the re-auth step) |
| user cancelled (Credential Manager) | `CANCELLED` | (no message) |
| anything else | `UNKNOWN` | "Sign-in didn't work. Try again." |

- Policy numbers go in `AutoFitConstants` (`PASSWORD_MIN_LENGTH = 8`, `PASSWORD_REQUIRES_DIGIT = true`), per CLAUDE.md §4.
- Email verification is not required to sign in (not asked for); noted as an open item.

## 3. Files and order (one commit per green part)

1. **Gradle + AGP 9 check.** `libs.versions.toml`: Google Services plugin, Firebase BoM + `firebase-auth`, `androidx.credentials`,
   `credentials-play-services-auth`, `googleid` (current stable, checked with Context7/maven at build time, versions recorded here).
   Apply `com.google.gms.google-services`; `applicationId = "com.autofitmy"` (namespace unchanged). Build. **If the plugin fails
   on AGP 9 built-in Kotlin: STOP and report options** (spec §0); no downgrades.
2. **Domain** `domain/auth/`: `AuthUser`, `AuthState`, `AuthResult<T>` (sealed Success / Failure(AuthError)), `AuthError` enum,
   `AuthRepository` port (spec §3 + `signInWithEmail`, `createAccount`, `sendPasswordReset`, `reauthenticateWithPassword`),
   `PasswordPolicy` (pure check), `AuthGateDecision` (SignedOut -> SIGN_IN; SignedIn + profile missing -> PROFILE; else TODAY),
   `DeleteAccountDialogState` (erase default false).
3. **Data** `data/auth/`: `FirebaseAuthRepository`, `FirebaseAuthErrorMapper` (exhaustive mapping by error code string, so it is
   JVM-testable without Firebase classes), `GoogleSignInLauncher` (Credential Manager, takes an Activity, returns `AuthResult`),
   `FakeAuthRepository` + `SharedPreferencesFakeAuthStore` (debug switch). Wiring in `AutoFitApplication` (debug fake when the
   switch is on). Never store or log tokens.
4. **Presentation** `presentation/auth/`: `SignInScreen`, `CreateAccountScreen`, `AuthViewModel` (`StateFlow<AuthUiState>`),
   `AuthErrorText.kt`; `AutoFitNavHost` routes `SIGN_IN`, `CREATE_ACCOUNT` and the gate change; new TestTags.
5. **Profile hub "Account" section** + Sign out / Delete account dialogs (+ password re-auth dialog, Q4). Settings > Demo mode:
   fake-user switch (debug only).
6. **Tests** (below).
7. **Package name in tooling** (Q2): `appId` in the 25 `maestro/*.yaml` files, `fresh-test.ps1` (`com.autofitmy.test` runner and
   the uninstall hint), `monkey-check.ps1`, `perf-check.ps1`, `release-smoke.ps1`; `maestro/common/launch-today.yaml` taps the
   debug fake-user button when visible (Q3). `backup-real.ps1` unchanged (owner's call).
8. Docs: report, design-changes entry, security-audit update (Google/Firebase auth; local data never uploaded; what Firebase holds:
   uid, email, display name, photo URL, provider, password hash for email accounts), ch5 note.

## 4. Tests

- JVM (fakes, no network): `AuthGateDecisionTest` (signed out -> SIGN_IN; signed in -> TODAY; signed in + no profile -> PROFILE;
  sign-out -> SIGN_IN), `PasswordPolicyTest` (`abcdefgh` fails, `abcdefg1` passes, `abc1` fails, 8 digits passes, empty fails),
  `FirebaseAuthErrorMapperTest` (every row of the table, unknown code -> UNKNOWN), `AuthErrorTextTest` (exact strings, CANCELLED
  -> null), `AuthViewModelTest` (create account with a weak password shows the rule and never calls the repository; offline maps to
  the offline line; cancel shows nothing), `DeleteAccountDialogTest` (erase off by default; erase on calls the local wipe;
  RECENT_LOGIN_REQUIRED -> re-auth step).
- Instrumented (fresh-test): `SignInFlowTest`: fake signed-out repo -> Sign-in screen with the Google button, email fields and the
  Create account link; Create account shows the password rule text; fake signed-in -> app start reaches Today/Profile setup.
- Maestro `maestro/google-signin.yaml` (owner checklist): debug fake-user path only (no real Google or Firebase call), Account
  section visible, Sign out returns to Sign-in. Smoke: whole suite (`regression.ps1 -Quick`), since navigation, TestTags and the
  package name change.

## 5. Risks

- Google Services plugin vs AGP 9 (part 1 STOP rule).
- Real Google sign-in cannot be automated; it needs the owner on the emulator with a Google account and the debug SHA-1
  registered in Firebase. Listed under "could not verify" unless the owner tries it.
- One account per email (Firebase default): the same email via Google and via password becomes one account; Google sign-in can
  replace an unverified password provider. Noted for the write-up.
- The package switch empties AutoFit_Fresh; smoke flows set up their state through the UI already, but the first full suite run
  after the switch may show setup-order issues.
- Firebase may later need App Check; out of scope.
- HIGH-RISK review (plan-review yes): spec-reviewer with model opus + pr-review-toolkit test-coverage and silent-failure agents.
