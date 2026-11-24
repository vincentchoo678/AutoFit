# google-signin (Ch5 note)

- Built: an account system with Firebase Authentication. A sign-in gate sits in front of the whole app: Continue with Google
  (Credential Manager) or email and password (Create account, Forgot password). Email/Password accounts must verify their email
  (Verify your email screen: Resend with a 60 s cooldown, I've verified, Sign out); Google accounts skip it. Profile > Account has
  Sign out and Delete account (re-authentication when Firebase asks; "Erase data on this phone" off by default).
- Password policy: min 8 characters + a number, enforced by Firebase, checked locally first, and shown under the password field
  ("At least 8 characters, including a number.").
- Local-first stays true: signing in uploads nothing; Firebase holds only the account. `applicationId` is now `com.autofitmy`.
- Tests: 91 new JVM tests (gate decision, password policy, Firebase error mapping, Google fallback order, debug fake-user guard,
  error wording, three view models), unit total 1697; instrumented `SignInFlowTest` 5/5 and `AccountSectionTest` 3/3 on AutoFit_Fresh
  (fake repository, no network).
- Maestro: `maestro/google-signin.yaml` PASS (debug test user only, no Google or Firebase call).
- Screenshots: `docs/reports/screens/google-signin/google-signin-03-create-weak-password-blocked.png`,
  `google-signin-04-verify-email-not-yet.png`, `google-signin-02-signin-screen.png`.
- Not verified on a device: a real Google sign-in and a real email/password sign-up (need the owner's Google account and inbox).
