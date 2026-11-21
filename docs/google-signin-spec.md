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
