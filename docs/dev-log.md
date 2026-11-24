# Development log (AI-use disclosure)

The module requires AI use to be disclosed. One row per working session: which AI tool or chat did what, and what the owner checked
himself before committing. Specs are written in the design chat (Claude), implemented by local Claude Code, and tested and committed
by the owner.

| Date | Tool / chat | What the AI did | What the owner checked | Commit |
|------|-------------|-----------------|------------------------|--------|
| 2026-11-20 | Design chat (Claude) | Wrote `docs/exercise-guidance-spec.md`; drafted the 184 exercise guides in `app/src/main/assets/exercise_guides.json` (checked by script against the seed list, step count, line length, muscle vocabulary); created `docs/meetings.md`; marked design changes 1, 23, 24 approved and added 28 | Every guide reviewed in `docs/exercise-guides-review.md` (fill in when done) | (pending) |
| 2026-11-23 | Claude Code (autopilot) | Implemented done-as-planned, roborazzi-screenshots, ui-ux-review via /ship-spec (evidence-pack stopped: device runs killed for memory, then emulator crash); auto-decided: calibration keeps PLANNED sets; all-PLANNED session gives no RIR signal (owner confirmed) | Owner: review ship cards and merge (pending) | 410373c..6d2ceac (+ report commit; evidence-pack WIP 127e83f..d87cd82) |
| 2026-11-23 (evening, to 24 Nov 01:05) | Claude Code (autopilot) | Implemented post-deload via /ship-spec (SHIP) and ui-polish-v2 (built, reviewed CLEAN; stopped at the last smoke flow: emulator froze after regression was killed for memory); auto-decided: BeginnerRedHoldTest.case13 cut -> hold (spec 2.5) | Owner: cold boot AutoFit_Fresh, finish ui-polish-v2 smoke-workout-log-finish, review ship cards and merge (pending) | 2be8382..df1601f |
| 2026-11-24 | Claude Code (autopilot) | Implemented google-signin via /ship-spec (plan-review: owner decisions Q1-Q4 + email verification, written into the spec addendum): Firebase Auth with Google and Email/Password, sign-in gate, Verify your email, Account section, applicationId com.autofitmy; no auto-decisions | Owner: review the ship card and merge; Pixel_8 backup before install; real sign-in check (pending) | 35cb29f..(autopilot report commit) |
| 2026-11-24 (evening) | Claude Code (autopilot) | Implemented api-proxy (Cloudflare Worker backend/proxy + Android proxy transport; plan-review: owner Q1-Q4) and profile-today-polish via /ship-spec; no auto-decisions | Owner: merge train, deploy the proxy (README), revoke the old key, review screenshots (pending) | 333a4e3..9aa5c51 |
