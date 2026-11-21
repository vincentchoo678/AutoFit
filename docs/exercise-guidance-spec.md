# Spec: exercise-guidance (how-to text, muscles worked, read-aloud button, owner videos)

`/implement-spec docs/exercise-guidance-spec.md`. Report to `docs/reports/exercise-guidance-report.md`.
Written 20 Nov 2026 after a code read through the laptop bridge. Run after `workflow-tooling` is committed.
**Schema change: no. AI change: no. New dependency: no.** Design change 28.

## 0. Ground rules (CLAUDE.md applies in full)
- Smallest change; `domain/` stays pure Kotlin; nothing in `data/ai/` changes. New numbers only in `AutoFitConstants`.
- Never weaken or delete existing tests; if an existing assertion about behaviour would change, STOP and list it.
- Never a Gradle `connected*` task; install nothing. Never change model strings; never read `local.properties`.
- **No new Gradle dependency.** Text-to-speech is the Android framework `android.speech.tts.TextToSpeech`; video is the framework
  `android.widget.VideoView` inside Compose `AndroidView`; JSON uses the existing kotlinx-serialization.
- Plan first: name the real classes you will touch (names below come from the 20 Nov code read and may be slightly off).
- Report: files changed, real test counts, anything not verified, choices beyond the spec, and a Write-up section.

## 1. Why (supervisor rule, recorded 20 Nov in `docs/meetings.md`)
"Anything that makes the app more beginner-friendly for people who want to get fit, regardless of age." A beginner who opens a
routine sees exercise names they may not know, with no way to learn the movement inside the app. Fitbod has text instructions and
muscle groups but no voice; this adds text, muscles worked, an optional read-aloud of the same text, and a few owner-filmed videos.

## 2. Content (ALREADY WRITTEN, do not rewrite)
- `app/src/main/assets/exercise_guides.json` exists (written 20 Nov, 184 entries = every strength seed exercise in
  `MasterExerciseSeedData`, keyed by exact seed `name`). Shape:
  `{"version":1,"guides":[{"name","primary":[..],"secondary":[..],"steps":[3-5 strings],"mistake":string}]}`.
- Muscle names come from a fixed vocabulary (list it as a constant set in the domain, used by the content test):
  Chest, Upper chest, Front delts, Side delts, Rear delts, Triceps, Biceps, Forearms, Lats, Upper back, Traps, Lower back, Core,
  Obliques, Serratus, Quads, Hamstrings, Glutes, Adductors, Abductors, Calves, Hip flexors.
- Cardio exercises, custom exercises and imported unknown names have NO guide (by design).
- The owner reviews the text using `docs/exercise-guides-review.md`. Edits go into the JSON only; never hard-code cue text in Kotlin.
- Do not change any text in the JSON. If a test you write fails because of the content, STOP and list the entries.

## 3. Domain (`domain/guide/`, pure Kotlin)
- `ExerciseGuide(name, primaryMuscles: List<String>, secondaryMuscles: List<String>, steps: List<String>, mistake: String)`.
- `interface ExerciseGuideRepository { suspend fun guideFor(exerciseName: String): ExerciseGuide? }` (match the name exactly as
  stored; return null for unknown, custom and cardio).
- `fun spokenText(guide: ExerciseGuide): String` builds the read-aloud script from the SAME text that is shown:
  `"<name>. Works your <primary joined with 'and'>. Step 1. <s1> Step 2. <s2> ... Watch out for this: <mistake>"`.
  Secondary muscles are not read (keep it short).
- `interface InstructionSpeaker { val state: StateFlow<SpeakerState>; fun speak(utteranceId: String, text: String); fun stop() }`,
  `enum SpeakerState { INITIALISING, READY, SPEAKING, UNAVAILABLE }`.
- Constants in `AutoFitConstants`: `GUIDE_MIN_STEPS = 3`, `GUIDE_MAX_STEPS = 5`, `GUIDE_MAX_LINE_CHARS = 140`,
  `GUIDE_SPEECH_RATE = 0.95f` (slightly slower than default, easier to follow mid-set).

## 4. Data
- `data/guide/AssetExerciseGuideRepository(assets)`: parses the JSON once (lazy, on `Dispatchers.IO`) into a map with
  `@Serializable` DTOs; a malformed file logs one error and behaves as "no guides" (never crash; the rest of the app is unaffected).
- `data/guide/AndroidInstructionSpeaker(context)`: wraps `TextToSpeech`.
  - Created lazily on the first tap of "Hear instructions" (no TTS engine start on app launch). One instance in `AutoFitApplication`.
  - Language: `Locale.UK`, falling back to `Locale.US`, then `Locale.ENGLISH`; if `setLanguage` returns `LANG_MISSING_DATA` /
    `LANG_NOT_SUPPORTED` for all, or `onInit` fails, state = `UNAVAILABLE`.
  - `setSpeechRate(GUIDE_SPEECH_RATE)`; `AudioAttributes(USAGE_ASSISTANCE_ACCESSIBILITY or USAGE_MEDIA, CONTENT_TYPE_SPEECH)`.
  - Audio focus: request `AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK` (AudioFocusRequest, API 26 is fine) before speaking so the user's
    music ducks instead of stopping; abandon it on done / stop / error (`UtteranceProgressListener`).
  - `stop()` stops speech immediately. Comment: speech is on-device; the text never leaves the phone (Google TTS may use network
    voices only if the user chose that in system settings; no AutoFit data is sent by the app).
- No change to `data/ai/`, the routine payload or the swap payload. Guides are never sent to the AI.

## 5. UI (reuse `AppCard`, `InfoChip`, `PrimaryButton`/`SecondaryButton`, `TextAction`, the existing sheet in `common/ui/Sheet.kt`)
- **One shared composable** `ExerciseGuideContent(guide, video, speakerState, onHear, onStop)`:
  1. "Muscles worked": primary muscles as `InfoChip`s, then "Also: <secondary>" in body text (omit when empty).
  2. Video box (only when a video exists, section 6).
  3. "How to do it": numbered steps (1., 2., ...), body 16 sp; then "Watch out: <mistake>".
  4. Button row: `SecondaryButton` with a speaker icon, "Hear instructions"; while speaking it reads "Stop" (stop icon).
     `INITIALISING`: button shows "Hear instructions" disabled with a small progress indicator. `UNAVAILABLE`: button hidden and a
     caption "Read-aloud isn't available on this phone." Minimum 48 dp, contentDescription set.
  The voice reads ONLY the instructions, and ONLY when this button is tapped. No voice anywhere else in the app (no set, rest or
  weight cues). Do not add a Settings switch (nothing plays without a tap).
- **Library > Exercise detail** (`ExerciseDetailScreen`): an `AppCard` "How to do it" with `ExerciseGuideContent`, placed after the
  name/availability block and before "Your history". No guide: card hidden for cardio; for custom/unknown strength exercises show
  "No instructions for this exercise." with no button.
- **Workout screen** (`WorkoutScreen`): in each exercise card's existing overflow menu add a FIRST item "How to do it" (only when a
  guide exists), plus a 48 dp info icon button beside the exercise name (contentDescription "How to do <name>"). Both open a bottom
  sheet titled with the exercise name containing `ExerciseGuideContent`. Edit mode of a finished workout: same.
- Speech stops when the sheet is dismissed, when leaving the detail screen, on `ON_STOP` of the lifecycle, and when another guide
  starts. Only one utterance at a time.
- ViewModels own the state: `guide`, `speakerState`; actions `hear()` (calls `speak(exerciseName, spokenText(guide))`) and `stop()`.
  ViewModels depend on the domain interfaces only (CLAUDE.md section 2).

## 6. Owner videos (few now, rest future work)
- Files: `app/src/main/res/raw/guide_<slug>.mp4`, slug = lower-case name with non-letters as `_` (e.g. `guide_barbell_squat.mp4`).
  Planned set (owner films): Barbell Squat, Barbell Bench Press, Deadlift, Overhead Press, Barbell Row, Goblet Squat.
- `data/guide/GuideVideos.kt`: an explicit `Map<String, Int>` from exercise name to `R.raw.*` for ONLY the files present when you
  run this spec (list them in the report). If none are present, the map is empty and everything else still ships; adding a video
  later = drop the file + add one map line.
- Player: `VideoView` in `AndroidView`, 16:9 box with rounded corners, muted (`setVolume(0f, 0f)`), looping, starts when shown,
  `stopPlayback()` on dispose. A tap toggles pause/play. Below it a caption "Filmed by the developer." No controls bar.
- When a guide is being read aloud the video keeps playing muted (no conflict).
- Owner filming notes (for the report, not code): side-on at about 45 degrees, whole body in frame, 6-10 s, 2 clean reps, 720p,
  H.264, no sound, under 3 MB each (compress with HandBrake "Fast 720p30" if needed). Report the APK size before and after.

## 7. Tests
JVM (content, read from `app/src/main/assets/exercise_guides.json` by file path):
- Every non-cardio name in `MasterExerciseSeedData.seedExercises` has exactly one guide; every guide name is a seed name (catches typos).
- Each guide: 3-5 steps, every line <= `GUIDE_MAX_LINE_CHARS`, ends with a full stop; primary non-empty; all muscles in the vocabulary;
  no muscle in both primary and secondary.
- `GuideVideos` keys are all guide names (empty map passes).
Domain / data:
- `spokenText`: order is name, primary muscles, steps in order, mistake; secondary not included; two primaries joined with "and".
- Repository: known name -> guide; unknown, custom and cardio names -> null; malformed JSON -> null for all, no exception.
ViewModel (fake `InstructionSpeaker`):
- `hear()` speaks exactly `spokenText(guide)`; `stop()` stops; a second `hear()` on another exercise stops the first;
  dismiss / clear calls `stop()`; `UNAVAILABLE` hides the button state.
- Privacy: the existing payload tests stay green; add one assertion that no guide step text appears in the routine payload JSON
  for a routine containing Barbell Squat.
androidTest `ExerciseGuideFlowTest` (PlateauFlowTest pattern: in-memory DB, fake speaker, no real TTS):
1. Exercise detail for Barbell Squat shows "Muscles worked", "Quads", step 1 text and "Hear instructions"; tap -> fake speaker got the
   script and the button reads "Stop"; tap Stop -> fake stopped.
2. Workout screen: info icon on Barbell Squat opens the sheet with the same content; dismiss -> fake stopped.
3. A custom exercise shows "No instructions for this exercise." and no button.

## 8. Report Write-up (draft section 28 for `docs/report/design-changes.md`)
Proposal said / Built / Why (supervisor's beginner rule, Fitbod gap) / Evidence / Supervisor approval: covered by the 20 Nov rule
(beginner-friendly). Note: content drafted with AI help and checked by the owner (`docs/exercise-guides-review.md`); no AI at runtime.

## 9. Owner checklist (AutoFit_Fresh only; no Room change, so no Pixel_8 backup)
1. Library > Barbell Squat: card shows muscles, steps, "Watch out". Tap Hear instructions: it reads name, muscles, steps, mistake. Stop works.
2. Play music, then tap Hear: music gets quieter, comes back after.
3. Start a workout: info icon and menu item open the sheet; closing the sheet stops the voice; locking the phone stops it.
4. A cardio exercise shows no card; a custom one shows "No instructions for this exercise."
5. With a video file present: it loops, muted, tap pauses. Without: no empty box.
6. Settings > Accessibility > Text-to-speech: switch the engine off or remove voices if possible -> the caption appears, no crash.
