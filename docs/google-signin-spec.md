# Spec: google-signin (Google account sign-in with Firebase Authentication)

Save as `docs/google-signin-spec.md`. Run with `/implement-spec docs/google-signin-spec.md`.
Report to `docs/reports/google-signin-report.md`.

**Why:** the lecturer requires a Google account system (security marks). Accounts are also the base for the API proxy
(`api-proxy-spec.md`, it verifies the sign-in) and for circles (`circles-spec.md`). **Run order (post-report sprint):**
1 google-signin -> 2 api-proxy -> 3 adherence-review -> 4 circles.

## 0. Ground rules
- Follow `CLAUDE.md`. Do NOT change model strings. Do NOT read `local.properties`. No test calls the network.
- **Local-first stays true:** all training data (workouts, readiness, Health Connect, measurements, routines) stays on the device.
  Signing in uploads NOTHING. Firebase holds only the account itself (and, later, circle data from `circles-spec.md`).
- Layering: `domain/` gets a pure `AuthRepository` port and models; Firebase and Credential Manager live only in `data/`
  (and the Activity hand-off in `presentation/`). Manual DI in `AutoFitApplication`.
- New dependencies are allowed for this spec only: Google Services Gradle plugin, Firebase BoM + `firebase-auth`,
  `androidx.credentials`, `androidx.credentials:credentials-play-services-auth`, `com.google.android.libraries.identity.googleid`.
  Use current stable versions via `libs.versions.toml`; record them in the report. **AGP 9 check first:** confirm the Google
  Services plugin works with AGP 9 built-in Kotlin. If it does not, STOP and report options (e.g. reading the config values into
  resources manually) instead of downgrading anything.
- Plan first: the app start path (`AutoFitNavHost`, first-run profile setup), where small settings are stored, backup rules
  (`backup_rules` / `data_extraction_rules`), and every place the AI client is called.

## 1. Owner decisions BEFORE running (fill in, then run)
- **D1 Package name.** `applicationId` is `com.autofit` today. Play Store package names are permanent and global, and Firebase is
  registered against it. Recommended: `com.autofitmy.app` (the owner owns autofitmy.com). Changing it makes a NEW app on the emulator:
  the old install and its data stay under `com.autofit`. Owner: back up real data first (`scripts\backup-real.ps1`), or keep
  `com.autofit` if it is free on Play Console. Decision: **`com.autofitmy`** (owner, 21 Nov 2026; registered in Firebase under this name). The agent changes `applicationId` only, never `namespace`.
- **D2 Firebase project** created by the owner (section 5) and `app/google-services.json` in place. Without it, STOP.

## 2. Behaviour
- **Sign-in gate:** if there is no signed-in user, the app opens a Sign-in screen BEFORE profile setup or the app shell:
  AutoFit logo/wordmark, one line ("Sign in to save your account and use AI features"), a **Continue with Google** button,
  and links to Privacy policy (`https://autofitmy.com/privacy`) and Terms (`https://autofitmy.com/terms`).
- Flow: Credential Manager `GetGoogleIdOption` (serverClientId = `default_web_client_id` from google-services; first try
  `filterByAuthorizedAccounts = true`, then `false`) -> `GoogleIdTokenCredential` -> Firebase
  `signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))`. Fall back to `GetSignInWithGoogleOption` (the button
  flow) when no credential is available.
- Errors: cancelled -> stay on the screen, no message; no network -> "You're offline. Connect once to sign in."; other ->
  "Sign-in didn't work. Try again." Debug log only the exception class, never tokens.
- After the first sign-in the app works fully offline; Firebase keeps the session.
- **Existing installs:** on update, signed-out users see the gate once. Their local data is untouched and visible after sign-in.
  Nothing is linked or uploaded.
- **Profile hub, new "Account" section:** name and email; **Sign out** (confirm; local data stays on the phone; AI features and
  circles need sign-in again); **Delete account** (confirm dialog that says: deletes the AutoFit account and any circle membership;
  workouts on this phone stay unless they also tap "Erase data on this phone" in the same dialog, unchecked by default). Firebase
  may require recent login: re-run the Google flow, then delete. Google Play requires in-app account deletion.
- Debug only: an "AuthGate: fake signed-in user" switch so instrumented tests and demo mode never need Google.

## 3. Domain and data
- `domain/auth/`: `AuthUser(uid, displayName, email, photoUrl?)`, `AuthState` (SignedOut / SignedIn), `AuthRepository` port:
  `observe(): Flow<AuthState>`, `currentUser(): AuthUser?`, `idToken(forceRefresh: Boolean): AuthResult<String>`,
  `signOut()`, `deleteAccount(): AuthResult<Unit>`. Google sign-in itself takes an Activity: keep that call in
  `data/auth/GoogleSignInLauncher` invoked from the screen, returning a domain result.
- `idToken` is what the API proxy and circles use. Never store or log it; always fetch from Firebase (it refreshes itself).
- Backup: nothing new to back up; confirm the Firebase local session is not in cloud backup (add exclusions if needed).

## 4. Tests
- JVM: gate decision (signed out -> sign-in screen; signed in -> normal start; first run still reaches profile setup after sign-in),
  delete-account dialog logic (erase checkbox default off), error-to-message mapping. Fakes for `AuthRepository`.
- Instrumented (fresh-test): with the fake signed-in switch the app starts normally; with a fake signed-out repository the Sign-in
  screen shows and the Google button is present (no real Google call).
- No existing test may need a real account; fix wiring with the fake, never by skipping tests.

## 5. Owner setup checklist (before running)
1. console.firebase.google.com with the AutoFit Gmail -> Add project "AutoFit" (Analytics off is fine).
2. Add Android app with the D1 package name. Add the **SHA-1** of the debug keystore
   (`.\gradlew.bat signingReport`) and of the release keystore.
3. Authentication -> Sign-in method -> enable **Google**; support email hello@autofitmy.com.
4. Download `google-services.json` to `app/`. Add `app/google-services.json` to `.gitignore` (not a secret, but keep the repo clean).
5. Later, when publishing: add Play App Signing's SHA-1 from Play Console to Firebase too, or sign-in fails in Play builds.

## 6. Verification and report
Build, unit and instrumented tests, real counts, do not commit. Report: dependency versions, AGP 9 compatibility result, files,
the gate flow (text diagram), what data Firebase holds, and a **Write-up** for design-changes.md plus a security-audit update
(new: authentication via Google/Firebase; local data never uploaded).

## Addendum (owner, 24 Nov)

Owner decisions on the plan in `docs/reports/google-signin-report.md` §0 (24 Nov): Q1 A, Q2 yes, Q3 yes, Q4 yes. This addendum is
part of the spec; where it differs from the sections above, it wins.

**A1. Email/Password accounts (Firebase Email/Password is ON, email enumeration protection ON).**
- The Sign-in screen also has Email and Password fields, "Sign in", "Forgot password?" and "Create account".
- **Create account** screen: Email, Password, and under the password field, always visible:
  "At least 8 characters, including a number." Firebase enforces the same policy (min 8 characters + at least one number).
  A local check with the same rule runs before any network call and shows that line in the error colour. Firebase stays the
  authority: its policy error maps to "Use at least 8 characters, including a number."
- Forgot password sends the Firebase reset email. The reply never says whether the email exists:
  "If an account exists for that email, we sent a reset link."
- Error messages:

| Cause | Message |
|---|---|
| password policy / weak password | "Use at least 8 characters, including a number." |
| email already used (Create account) | "An account with this email already exists. Sign in instead." |
| wrong email or password | "Email or password is wrong." |
| badly formed email | "Enter a valid email address." |
| too many attempts | "Too many tries. Wait a minute and try again." |
| no network | "You're offline. Connect once to sign in." |
| cancelled (Google) | no message |
| anything else | "Sign-in didn't work. Try again." |

- Policy numbers live in `AutoFitConstants`.

**A2. Email verification is required for Email/Password accounts** (security marks; api-proxy rejects `email_verified=false`).
- After Create account, the app sends the verification email and shows a **Verify your email** screen: the address, **Resend**
  (60 s cooldown), **I've verified** (reloads the user from Firebase, then re-checks), and **Sign out**.
- The app stays on that screen until the email is verified. Google accounts skip it (Google emails are verified).
- Gate decision: SignedOut -> SIGN_IN; SignedIn + email not verified -> VERIFY_EMAIL; SignedIn + verified + no profile -> PROFILE
  (first-run setup); otherwise TODAY.
- The debug fake user can be set unverified, so tests and the Maestro flow can show the Verify screen without Firebase.

**A3. Package name and tooling (Q2).** `applicationId` becomes `com.autofitmy` (namespace stays `com.autofit`). Every script and
Maestro flow that targets the app uses the new id, EXCEPT `scripts\backup-real.ps1`, which stays on `com.autofit` (real data).

**A4. Getting past the gate in debug builds (Q3).** Debug builds only: the Sign-in screen shows "Debug: continue as test user",
which turns on the fake signed-in user (saved in prefs). Settings > Demo mode has the matching switches (fake user on/off, fake
email verified on/off). `maestro/common/launch-today.yaml` taps the button when it is visible. Release builds never show it.

**A5. Delete account for Email/Password users (Q4).** When Firebase asks for a recent login, a "Confirm your password" dialog
re-authenticates, then the account is deleted. Google users re-run the Google flow (as in §2).
