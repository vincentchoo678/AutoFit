# Spec: circles (train with friends and family, v1)

Save as `docs/circles-spec.md`. Run with `/implement-spec docs/circles-spec.md`.
Report to `docs/reports/circles-report.md`. **Requires `google-signin` to be built.** Run order: 4th in the post-report sprint.

**Why:** adherence is the product ("if you're not having fun, you're not going to stick to it"). A small group that sees who trained
this week, with a shared team goal, keeps beginners showing up. v1 is deliberately small: no chat, no feed, no push notifications.

## 0. Ground rules
- Follow `CLAUDE.md`. Local-first is unchanged: circles share ONLY counts, never training details.
- **Shared data, exhaustively:** first name (from the Google display name, editable), sessions completed this week, the last day
  trained (date only), weeks-in-a-row streak. NEVER weights, sets, exercises, readiness, heart rate, check-in answers, measurements
  or routine content. A test enforces the member document's field list.
- New dependency allowed: `firebase-firestore` (same BoM as google-signin). Offline persistence on (Firestore default).
- `domain/circles/`: pure models, `CirclesRepository` port, pure maths. Firestore only in `data/circles/`. Manual DI.
- All limits in `AutoFitConstants.kt`: `CIRCLE_MAX_MEMBERS = 10`, `CIRCLES_PER_USER_MAX = 3`, `CIRCLE_NAME_MAX = 30`,
  `CIRCLE_INVITE_CODE_LENGTH = 8`.
- Plan first: where a workout is marked completed (the single hook point), how imported workouts are flagged (`importSource`),
  and the Today screen card order.

## 1. Firestore model
- `circles/{circleId}` (auto id): `name`, `ownerUid`, `createdAt`, `memberUids` (array, <= 10), `weeklyGoal` (int, total sessions),
  `inviteCode`.
- `circles/{circleId}/members/{uid}`: `firstName`, `joinedAt`, `weekKey` (ISO week of the member's local time zone, e.g. `2026-W49`),
  `sessionsThisWeek`, `lastTrainedDay` (`yyyy-mm-dd`), `streakWeeks`, `updatedAt`.
- `inviteCodes/{code}`: `circleId`, `createdAt`. Codes use an unambiguous alphabet (no 0/O, 1/I/L).

## 2. Security rules (`firestore.rules` in the repo, deployed by the owner)
- Only signed-in users. A user reads a circle and its members only if their uid is in `memberUids`.
- A member writes ONLY their own member document, and only the fields in section 1 (`keys().hasOnly(...)`), with sane values
  (`sessionsThisWeek` 0-21, `streakWeeks` 0-520, string lengths bounded).
- Create circle: `ownerUid == auth.uid`, `memberUids == [auth.uid]`, valid name length, goal 1-100.
- Join: an update to `circles/{id}` whose only change is adding `request.auth.uid` to `memberUids`, size stays <= 10.
  Knowing the circle id requires the invite code: `inviteCodes` allow `get` for signed-in users but deny `list`.
- Leave: a member may remove only their own uid (and delete their member doc). Owner may remove others, rename, change the goal,
  rotate the invite code, delete the circle.
- Everything else denied. Rules are part of the security marks: explain each rule in the report.

## 3. Behaviour
- **Consent before first create or join** (dialog, once): "Members see your first name and how many workouts you did each week.
  Never your weights, health data or readiness." Buttons: I agree / Not now.
- **Create circle:** name, weekly goal (default 3 x members, editable by owner). Shows the invite code and a Share button
  ("Join my AutoFit circle: code ABCD2345").
- **Join:** "Join with code" field. Wrong code: "That code didn't work." Full circle: "This circle is full (10 people)."
- **Updating counts:** when a workout is completed (NOT imported, NOT demo mode), recompute this week's count from local data
  (pure function over completed workouts in the current ISO week, local time) and write the member doc for each circle the user
  is in. Also recompute on app start (handles week rollover and offline catch-up). Editing or deleting a past workout recomputes.
- **Streak:** consecutive ISO weeks with >= 1 completed session, counted locally (pure function), current week counts once it has
  a session.
- **Today card** (below readiness, only when in a circle): "<Circle name>: 7 of 12 this week" with a progress bar and member
  initials with a check for those who trained this week. Tap opens the circle.
- **Circle screen:** team goal progress; members list (first name, sessions this week, "trained today/yesterday/3 days ago",
  streak); invite code + Share; Leave; owner menu (rename, goal, remove member, new invite code, delete circle).
- **Sign out / delete account** (from google-signin): sign out hides circles; delete account removes the user from every circle
  and deletes their member docs first. Owner deleting their account: ownership passes to the earliest-joined member; an empty
  circle is deleted.
- Offline: screens show cached data with "Last updated <time>"; writes queue (Firestore offline).

## 4. Tests
- JVM pure: ISO week key across year end and time zones; weekly count (imported and demo excluded, edited/deleted workouts);
  streak across gaps and year end; team goal progress; invite code alphabet and length; shared-field allowlist (the member
  document built from domain data contains exactly the section 1 fields).
- JVM with fake repository: consent once; create, join (wrong code, full), leave, owner transfer, delete account order.
- Rules: `firestore.rules` tests with the Firebase emulator (`@firebase/rules-unit-testing`, Node) if Node and Java are available;
  otherwise write the tests and report that the owner must run them. Cover: non-member read denied, writing another member's doc
  denied, extra field denied, join by adding someone else denied, list on inviteCodes denied.
- Instrumented (fresh-test) with fakes: Today card shows, circle screen renders, consent dialog flow.

## 5. Verification and report
Build, unit and instrumented tests, real counts, do not commit. Report: Firestore model, rules with one-line explanations, the
shared-data allowlist, files, and a **Write-up** for design-changes.md and the security audit (rules, data minimisation).

## 6. Owner setup
1. Firebase console -> Firestore -> create database (region `asia-southeast1`, production mode).
2. Deploy rules: `firebase deploy --only firestore:rules` (Firebase CLI with the AutoFit Gmail).
3. Emulator check: two emulator profiles or a second device with another Google account; create a circle on one, join with the
   code on the other, finish a workout, watch the count update.
