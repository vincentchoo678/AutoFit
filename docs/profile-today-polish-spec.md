# Spec: profile-today-polish (Profile hub organised like a standard app profile; Today's secondary actions look tappable)

Run order / queue row: after api-proxy (before the 5 Dec report cut-off). Owner decision: 24 Nov (owner: "profile tab is not
organised, not what apps usually look like"; design review in the claude.ai chat). `/ship-spec docs/profile-today-polish-spec.md`.
Report: `docs/reports/profile-today-polish-report.md`. Schema change: no. AI change: no. plan-review: no.

## 0. Ground rules
CLAUDE.md applies in full. Layout and wording only: no change to any training rule, readiness, prescription, data or navigation
destination. Every existing TestTag keeps its id (move it with its element; never rename). STOP if a change would need a new
string in `domain/`, a schema change, or removing a feature from the hub.

## 1. Why
Design review of the current screens (`docs/reports/screens/google-signin/google-signin-01-profile-account.png`,
`app/src/test/screenshots/today_green_light.png`) against Material 3 / platform conventions:

Profile hub (`presentation/profile/ProfileHubScreen.kt`, `presentation/auth/AccountSection.kt`):
1. No identity header: apps open Profile with who you are (initials/photo, name, email); here the account sits mid-screen.
2. Two visual systems mixed: two boxed cards, then a flat list.
3. Six list rows with no section headers (training, data and app items look the same).
4. "Delete account" (red, destructive) on the main Profile screen; conventions put it inside an Account screen, at the bottom.

Today (`presentation/today/TodayScreen.kt`):
5. "See details", "Choose another day", "Start an empty workout" are `TextAction`s that read as plain text, not buttons.
6. In light theme the "Up next" card is solid black (`InkCard`), visually heavier than the readiness card above it.
7. Insight lines ("Squat is up 12% in 4 weeks.") are bullet dots in grey boxes; reads as a list, not as highlights.

## 2. Rule

### 2.1 Profile hub, new order (top to bottom)
```
[AB]  Test user                          >    <- identity header, tappable -> Account screen
      test.user@autofit.debug
TRAINING                                      <- section header (labelSmall, TextSecondary, uppercase)
  Training profile   Consistent · 3 days · Full gym   >   (-> existing Edit profile)
  Body measurements                                   >
  Exercise library                                    >
DATA
  Health Connect                       Connected      >
  Import workout history                              >
APP
  Settings                                            >
  How AutoFit uses AI                                 >

Sign out                                      <- plain row, TextPrimary (not red), confirm dialog as today
AutoFit 1.0.0
```
- **Identity header** (`ProfileIdentityHeader`): a 48 dp circle with the initials (first letters of the first two words of the
  display name; if no name, the first letter of the email; uppercase), the display name (titleMedium; if null, the email) and the
  email under it (bodyMedium, TextSecondary). The whole row is one tap target (min 48 dp) opening the new Account screen. Keep the
  `account_email` TestTag on the email Text.
- **Training profile** becomes one list row; its trailing summary is `"<experience> · <n> days · <equipment>"`, built in
  presentation from the existing labels (`ExperienceLevel.label`, `equipmentText`). Tapping opens the existing Edit profile
  (same destination as today's "Edit"). Keep the Edit TestTag on this row, and keep the visible word "Edit" reachable: the row's
  content description is "Edit training profile". **Maestro flows that tap "Edit" must be updated to the row's id.**
- **Section headers:** TRAINING, DATA, APP. All rows use the existing `HubRow`, so one visual system: no boxed cards on the hub.
- **Sign out** moves to the bottom of the hub (same confirm dialog and ViewModel call as now).
- Debug builds: unchanged debug entries stay in Settings.

### 2.2 New Account screen (`presentation/auth/AccountScreen.kt`, route `ACCOUNT`)
Top bar "Account" with Back. Content: initials circle + name + email; provider line ("Signed in with Google" / "Signed in with
email"); then at the bottom, separated, **Delete account** (error colour) with the existing confirm dialog, "Erase data on this
phone" checkbox and re-auth flow, all reused from `AccountSection` / `AccountViewModel` unchanged. Sign out is also offered here
(same action). `AccountSection` is split into these two places; no behaviour in `AccountViewModel` changes.

### 2.3 Today
- **Text actions look tappable:** "See details", "Choose another day" and "Start an empty workout" use the accent colour of their
  surface and a trailing chevron icon (`Icons.AutoMirrored.Filled.KeyboardArrowRight`, 18 dp), min touch height 48 dp. Implement
  once in `TextAction` (`presentation/common/`) behind a parameter `showChevron: Boolean = false`, so other screens are unchanged
  unless they opt in.
- **Up next card:** light theme uses a tinted surface (`surfaceContainerHigh` or the theme's existing card surface) with dark text
  and the primary "Start workout" button in the accent fill; dark theme unchanged. Contrast must still pass `ThemeTest` (text 4.5:1).
- **Insights:** each insight is a small card with a leading icon chosen by insight kind (trend up -> `TrendingUp`, goal reached ->
  `CheckCircle`, otherwise `Lightbulb`), no bullet dot. Mapping lives in presentation; insight text unchanged.

### 2.4 Untouched
Readiness card content and colours, the week strip, charts, bottom navigation, all wording except the "Edit training profile"
content description and the provider line, all TestTag ids.

## 3. Expected numbers (JVM tests)
| # | Situation | Expected |
|---|---|---|
| 1 | name "Test user" | initials "TU" |
| 2 | name "vincent" | "V" |
| 3 | name null, email "sam@example.com" | "S" |
| 4 | name "  Ana  Maria  Lopez " | "AM" |
| 5 | name "" and email "" | "?" (never crashes) |
| 6 | profile Consistent, 3 days, gym full | summary "Consistent · 3 days · Full gym" |
| 7 | profile New, 1 day | "New to training · 1 day · <equipment>" (singular "day") |
| 8 | insight kinds | trend -> TrendingUp, goal -> CheckCircle, other -> Lightbulb |
| 9 | `TextAction(showChevron = false)` default | no icon (existing screens unchanged) |
| 10 | provider GOOGLE / PASSWORD | "Signed in with Google" / "Signed in with email" |
| 11 | light + dark Up next card colours | text contrast >= 4.5:1 (extend `ThemeTest`) |

## 4. End-to-end test (androidTest)
`ProfileHubLayoutTest`: hub shows header with name and email, section headers TRAINING / DATA / APP in that order, Sign out below
APP; "Delete account" does NOT exist on the hub; tapping the header opens Account, which shows Delete account.
Update `AccountSectionTest` to the new places.

## 5. Owner checklist (becomes `maestro/profile-today-polish.yaml`)
1. Launch (debug fake user). Today: "See details", "Choose another day", "Start an empty workout" visible.
2. Open Profile: "test.user@autofit.debug" visible near the top; "TRAINING", "DATA", "APP" visible; "Delete account" not visible.
3. Tap the header: "Account" screen, "Delete account" visible. Back.
4. Tap Training profile: Edit profile opens. Back.
5. Scroll down: "Sign out" visible below "How AutoFit uses AI".
Update every existing flow that taps "Edit" or expects "Delete account"/Sign out on the hub (`open-profile.yaml`, google-signin.yaml,
beginner-red-hold, done-as-planned, ui-polish-v2 and any other match from `grep -rln "Edit\|account_\|Sign out" maestro/`).
Run flows one at a time in the foreground (memory). Roborazzi: re-record profile and Today screenshots (light + dark).

## 5b. Screens that show this behaviour
Profile hub, new Account screen, Today (all readiness states: Green, Yellow, Red, Deload, no data), Edit profile entry point.

## 5c. Must NOT show
"Delete account" on the Profile hub; boxed cards on the Profile hub; bullet dots in Today insights; "RIR" in any new text.

## 6. Docs
design-changes DC 35 (UI reorganisation after design review), user-guide Profile section, PROJECT_STATE screens list.

## 7. Report impact (for Claude in claude.ai)
Ch 4 UI design: new Profile layout (screenshot). Ch 5 5.2.4 screenshots (re-take Profile, Account, Today). Ch 5: one paragraph
"UI iteration after a design review against platform conventions" (problems 1-7, changes, before/after screenshots).
