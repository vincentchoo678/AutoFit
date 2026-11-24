# profile-today-polish report

stacked on: spec/api-proxy

## 1. Plan (plan-review: no)

### Files and order
1. **Pure helpers + JVM tests first** (`presentation/profile/ProfileHubFormat.kt`): `initials(name, email)`, `trainingSummary(profile)`,
   `providerLine(user)`, `insightIconKind(insight)` (TREND_UP / GOAL / TIP), `upNextColors(palette)` (light: Fill surface, Ink text,
   TextBody secondary/caption, Ink button with OnInk text; dark: the current InkCard values unchanged). Tests: spec §3 rows 1-8, 10, 11
   (contrast >= 4.5 for every Up next text colour in both palettes, added to `ThemeTest`). Row 9 (`TextAction` default has no icon) as
   a Robolectric compose test next to `ScreenshotTest`.
2. **TextAction** (`common/ui/Buttons.kt`): `showChevron: Boolean = false`; with it, trailing `KeyboardArrowRight` 18 dp in the same
   colour, min height 48 dp. Other screens unchanged.
3. **Today** (`today/TodayScreen.kt`): chevrons on "See details", "Choose another day", "Start an empty workout"; Up next card drawn
   with `upNextColors` (light tinted, dark unchanged; "Workout in progress" card untouched); insights as small cards with a leading
   icon (TrendingUp / CheckCircle / Lightbulb; DeloadDue keeps its Fatigued tint), no dot. Insight text unchanged.
4. **Profile hub** (`profile/ProfileHubScreen.kt`): identity header (`ProfileIdentityHeader`: 48 dp initials circle, name or email,
   email with the `account_email` tag, one tap target -> Account), sections TRAINING / DATA / APP with `HubRow`s (Training profile row
   with the summary and content description "Edit training profile", new tag `profile_edit`), Sign out row at the bottom (plain text
   colour, same confirm dialog), version. No boxed cards.
5. **Account screen** (`auth/AccountScreen.kt`, route `ACCOUNT`): top bar "Account" + Back, initials + name + email, provider line,
   Sign out, then Delete account (error colour) at the bottom. `AccountSection.kt` is split: `AccountDialogs` (sign-out confirm, delete,
   re-auth: moved unchanged) is used by both the hub and the Account screen; `AccountViewModel` unchanged. Existing account tags move
   with their elements (`account_sign_out` on both Sign out entries, `account_delete` on the Account screen).
6. **Navigation** (`AutoFitNavHost.kt`): route `ACCOUNT` (Profile tab selected), hub header -> Account.
7. **androidTest**: new `ProfileHubLayoutTest` (spec §4); `AccountSectionTest` updated to open Account first.
8. **Maestro**: `maestro/profile-today-polish.yaml` from the owner checklist; update flows that tap the profile "Edit"
   (`common/set-profile.yaml`, `ui-polish-v2.yaml`) to `id: profile_edit`, and `google-signin.yaml` (Delete account now on the Account
   screen). `smoke-routine-editor.yaml`'s "Edit" is the routine menu, not the profile: unchanged.
9. **Roborazzi**: re-record Today (5 states x light/dark); add Profile hub and Account (light + dark).
10. Docs: design-changes **DC 36** (the spec says DC 35, which api-proxy took), user guide Profile section, PROJECT_STATE screens list.

### Tests
JVM: the helpers above (+ ThemeTest contrast, TextAction default). Screenshots re-recorded. androidTest: ProfileHubLayoutTest +
AccountSectionTest via fresh-test. Maestro: the spec flow, then the touched flows and the smoke flows for Today, Profile/beginner and
Settings, one at a time in the foreground (owner instruction; machine was low on memory earlier).

### Risks
- Spec says "keep the Edit TestTag on this row", but the hub's "Edit" has no tag today (flows tap the text). New tag `profile_edit`
  (no existing id renamed). Noted, not a conflict.
- Up next light colours: the spec allows "the theme's existing card surface": `Fill` (#F4F4F4). `TextSecondary` (#767676) is only
  ~4.2:1 on Fill, so the caption uses `TextBody` (#5A5A5A) to keep 4.5:1.
- Memory: Gradle, the emulator and Maestro together ran the machine out of memory earlier today; Gradle daemons are stopped after builds.

## 2. Changes
- `presentation/profile/ProfileHubFormat.kt` (new): `initials`, `identityTitle`, `trainingSummary`, `providerLine`.
- `presentation/today/TodayStyle.kt` (new): `InsightIconKind` + `insightIconKind`, `UpNextColors` + `upNextColors(palette)`.
- `presentation/profile/ProfileHubScreen.kt`: identity header (`ProfileIdentityHeader`), TRAINING / DATA / APP sections of `HubRow`s
  (status right-aligned after the title), Training profile row (tag `profile_edit`, content description "Edit training profile"),
  Sign out row at the bottom (tag `account_sign_out`), version. No cards.
- `presentation/auth/AccountScreen.kt` (new): `AccountScreen` (top bar "Account" + Back), `AccountContent` (initials, name, email with
  `account_email`, provider line, error, Sign out, Delete account last in the error colour), `InitialsAvatar`.
- `presentation/auth/AccountSection.kt`: `AccountSection` -> `AccountDialogs` (dialog code unchanged); `AccountCard` removed.
- `presentation/common/ui/Buttons.kt`: `TextAction(showChevron = false)`; with it, an 18 dp chevron and a 48 dp minimum height.
- `presentation/common/ui/Cards.kt`: `TintCard` (card box in caller colours).
- `presentation/today/TodayScreen.kt`: chevrons on See details / Choose another day / Start an empty workout; Up next in `upNextColors`;
  insight cards with icons (DeloadDue keeps the Fatigued tint).
- `presentation/navigation/AutoFitNavHost.kt`: route `account` (bottom bar shown, Profile tab), hub wiring to `AccountViewModel`.
- `presentation/common/TestTags.kt`: `PROFILE_HEADER`, `PROFILE_EDIT` (+ uniqueness list). No existing id renamed.
- Tests: `ProfileHubFormatTest` (9), `TodayStyleTest` (3), `ThemeTest` (+1), `TextActionChevronTest` (2), `ProfileScreenshotTest` (+2 x 2
  themes); androidTest `ProfileHubLayoutTest` (4, new), `AccountSectionTest` (updated).
- Maestro: `maestro/profile-today-polish.yaml` (new); `common/set-profile.yaml`, `ui-polish-v2.yaml` (tap `profile_edit`),
  `google-signin.yaml` (Delete account on the Account screen), `common/open-profile.yaml` (comment).
- Screenshots: Today 5 states x 2 themes re-recorded; `profile_hub_*`, `profile_account_*` added.
- Docs: design-changes DC 36, user guide section 7 Profile and account, PROJECT_STATE screens list.

### Choices beyond the spec
New tag `profile_edit` (no tag existed on "Edit"); caption on the light Up next card uses TextBody (TextSecondary is about 4.2:1 on Fill);
the Streak insight counts as goal met; the Account screen shows the bottom bar; hub status text right-aligned (the first render split the
row); Account actions are plain left-aligned rows like the hub's Sign out; the hub no longer shows the goal (spec summary format; the goal
stays in Edit profile).

### Pre-approved test edits (CLAUDE.md section 8)
- `app/src/androidTest/java/com/autofit/ui/AccountSectionTest.kt:19, :59`: `AccountSection(vm, googleIdToken)` -> `AccountScreen(vm,
  googleIdToken, onBack = {})`. Signature-only (spec section 4: "Update AccountSectionTest to the new places"); assertions unchanged.
- `ThemeTest.kt`: one test added, none changed. Today Roborazzi images re-recorded: spec section 5 "Roborazzi: re-record profile and
  Today screenshots (light + dark)".

## 3. Gates (real output, filtered)
| Gate | Result |
|---|---|
| Preflight | started 19:43; stopped after 26 min with no output (tail-buffered; the tree was being edited meanwhile). Baseline equals api-proxy's final gate (c347267: BUILD SUCCESSFUL, 1728/0); device AutoFit_Fresh only |
| Failing tests (2749a9f) | `22 tests completed, 13 failed`: NotImplementedError from the stubs and the chevron count (row 9 default already passing, as intended) |
| Build + unit | `assembleDebug testDebugUnitTest` green; JUnit XML **1747 tests, 0 failed** (api-proxy 1728, **+19**) on ed52480 |
| androidTest `fresh-test.ps1 -Class ProfileHubLayoutTest,AccountSectionTest` | first run (20:15) hung 72 min with no output: the owner stopped it and cold-booted AutoFit_Fresh. Re-run 21:35 with a 10-min timeout: `OK (7 tests)`, `PASS: 7 tests`, 63.9 s (log `docs/reports/test-runs/2026-11-24_2135-AccountSectionTest.txt`) |
| Maestro spec flow | `profile-today-polish` PASS (93 s) |
| Maestro touched flows | `google-signin` PASS (187 s), `ui-polish-v2` PASS (224 s) |
| Maestro smoke, one at a time, foreground (owner instruction) | today 133 s, history 410 s, plates 225 s, progress 327 s, rotation 234 s, routine-editor 146 s, settings 104 s, swap-offline 246 s, workout-log-finish 430 s, beginner-no-jargon 248 s, checkin 183 s, readiness-matrix 389 s: **12/12 PASS** (this build also contains api-proxy) |

## 4. Review
spec-reviewer (sonnet; not high-risk: no saved value, schema, data/ai or behaviour assertion): **CLEAN**, 3 nits. Nit 2 (the goal is no
longer on the hub) added to DC 36; nit 1 (the content description hides the summary for TalkBack) kept as the spec words it; nit 3 (Streak
-> goal icon) kept and documented. No fix round needed.

## 5. Could not verify
- The spec flow's `takeScreenshot` paths produced no files (relative path); the report screenshots are the Roborazzi images
  `app/src/test/screenshots/profile_hub_*.png`, `profile_account_*.png`, `today_*_light.png`.
- `regression.ps1 -Full` not run today (time and memory); every smoke flow and the touched flows passed individually instead.

## 6. KMP rules line
No domain change; all new code is presentation (Compose) with pure helpers unit-tested on the JVM.

## 7. Write-up
DC 36 in `docs/report/design-changes.md` (written). Ch5: `docs/report/ch5-notes/profile-today-polish.md`.
