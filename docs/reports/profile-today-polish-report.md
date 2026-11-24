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
