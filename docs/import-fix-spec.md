# import-fix spec

Small follow-up to `docs/strong-import-spec.md`. **No schema change, no new dependency, no AI change.**
CLAUDE.md applies in full. Do not read `docs/private/` (the owner's CSV) or `local.properties`.

## 1. More aliases (`domain/importing/StrongAliases.kt`)
Add exactly these 10 rows. Keys are canonical keys (`canonicalKey`: lowercase, hyphens as spaces, spaces collapsed).
Each target already exists in `MasterExerciseSeedData`, and each is the same exercise (equipment or attachment wording only).

| Key | Target |
|---|---|
| `calf press on seated leg press` | Leg Press Calf Raise |
| `incline row (dumbbell)` | Chest-Supported Dumbbell Row |
| `incline curl (dumbbell)` | Incline Dumbbell Curl |
| `triceps pushdown (cable straight bar)` | Triceps Pushdown |
| `flat leg raise` | Lying Leg Raise |
| `close grip pull down` | Close-Grip Lat Pulldown |
| `seated overhead press (dumbbell)` | Dumbbell Shoulder Press |
| `strict military press (barbell)` | Overhead Press |
| `seated calf raise (plate loaded)` | Seated Calf Raise |
| `lat pulldown wide grip (cable)` | Lat Pulldown |

Deliberately NOT aliased (they stay in the review step; do not add them): Triceps Extension, Dumbbell Press, Smith Machine Press,
Chest Fly, Close Grip Row (ambiguous); Decline Crunch, Chest Dip, Cable Twist, Knee Raise (Captain's Chair), Bicep Curl (Machine),
Lat Pulldown (Single Arm), Single Leg Calf press, Lunge (Dumbbell), Squat (Dumbbell), Seated Overhead Press (Barbell),
Bent Over One Arm Row (Dumbbell) (a different exercise from any library entry); anything with "Assisted" (existing rule).
No matching rule changes, no fuzzy matching.

## 2. Apply always visible (`presentation/importing/ImportScreen.kt`)
In the PREVIEW stage, the Apply button and its hint ("Decide every exercise above to continue.") move out of the scrolling
column into a bar pinned to the bottom of the screen: the scrolling content takes `weight(1f)`, the bar sits below it on the
surface colour with a top divider, and it respects the navigation-bar insets. Other stages are unchanged (no bar).
"Create all as custom" / "Skip all" stay where they are. No ViewModel change.

## 3. Tests
- `StrongNamesTest`: each of the 10 Strong names above (written as Strong writes them, e.g. `"Triceps Pushdown (Cable - Straight Bar)"`,
  `"Lat Pulldown - Wide Grip (Cable)"`) matches its target with `MatchRule.ALIAS` against the real seed names; two of the
  "not aliased" names (`"Triceps Extension"`, `"Chest Dip"`) stay unmatched. The existing "every alias target exists" test must pass.
- `SmokeTest` (instrumented): PREVIEW with 30 review items: "Apply" is displayed without any scroll.

## 4. Verification and report
`.\gradlew.bat assembleDebug testDebugUnitTest assembleDebugAndroidTest`, then install both APKs with `adb install -r` and run
`adb shell am instrument -w com.autofit.test/androidx.test.runner.AndroidJUnitRunner`. NEVER use a Gradle `connected*` task
(it uninstalls the app). Report in `docs/reports/import-fix-report.md`. Do not commit.

## 5. Owner emulator checklist
1. Import screen -> "Remove imported data" for the old batch -> confirm (its unused custom exercises are removed too).
2. Import the same CSV: the preview should say about **62 matched, 24 need a decision** (was 52 / 34).
3. Scroll the review list: Apply stays visible at the bottom the whole time.
4. "Create all as custom" -> Apply. Open "Leg Press Calf Raise" and "Chest-Supported Dumbbell Row" progress: imported history is there.
