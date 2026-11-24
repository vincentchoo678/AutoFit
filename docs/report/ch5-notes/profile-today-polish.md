# Ch5 note: profile-today-polish (24 Nov)

- **What was built:** a UI iteration after a design review against platform conventions (problems 1-7 in the spec). Profile opens with
  an identity header (initials, name, email) that leads to a new Account screen (provider, Sign out, Delete account at the bottom); the
  hub rows are grouped TRAINING / DATA / APP in one visual style. Today's secondary actions get chevrons and 48 dp targets, the light
  Up next card is a tinted surface instead of solid black, and insights are icon cards.
- **No logic change:** layout and wording only; AccountViewModel, training rules and data untouched; every existing TestTag kept.
- **Tests:** JVM 1747 (+19: initials, summary, provider, insight icons, Up next contrast >= 4.5:1 in both themes, TextAction chevron
  opt-in); androidTest ProfileHubLayoutTest 4 + AccountSectionTest 3 (7/7); Roborazzi Today 10 re-recorded + Profile hub/Account 4 new.
- **Maestro:** `maestro/profile-today-polish.yaml` PASS; google-signin and ui-polish-v2 updated and PASS; all 12 smoke flows PASS.
- **Screenshots (before/after for Ch5 5.2.4):** after: `app/src/test/screenshots/profile_hub_light.png`, `profile_account_light.png`,
  `today_green_light.png`; before: `docs/reports/screens/google-signin/google-signin-01-profile-account.png` and `today_green_light.png`
  at commit 68554e4.
