package com.autofit.domain.common

/**
 * Central tuning knobs for the Local Math Engine.
 *
 * Keeping every threshold in one object means the readiness/overload
 * algorithms stay pure functions of these constants — easy to tune during
 * FYP testing/validation without touching business logic, and easy to cite
 * as configurable parameters in your report.
 */
object AutoFitConstants {

    // ---- Readiness: RHR deviation thresholds (percent above 7-day baseline) ----
    /** Deviation at or below this is considered normal (fresh). */
    const val RHR_NORMAL_THRESHOLD_PERCENT = 3.0f

    /** Deviation at or below this (but above NORMAL) is moderate fatigue. */
    const val RHR_MODERATE_THRESHOLD_PERCENT = 7.0f

    // Anything above RHR_MODERATE_THRESHOLD_PERCENT is scored as fatigued (red signal).

    // ---- Readiness: RIR delta thresholds (actualRir - targetRir) ----
    /** If actual RIR fell short of target by more than this, score as fatigued. */
    const val RIR_FATIGUE_DELTA = -1.0f

    // delta >= 0            -> fresh
    // -1.0f <= delta < 0    -> moderate
    // delta < -1.0f         -> fatigued

    // ---- Automatic readiness ----
    /** A completed session older than this many days no longer counts as the RIR signal. */
    const val RIR_SIGNAL_MAX_AGE_DAYS = 7

    // ---- Progressive Overload: Green state ----
    const val OVERLOAD_PERCENT_MIN = 2.5f
    const val OVERLOAD_PERCENT_MAX = 5.0f
    const val BEGINNER_BASE_PERCENT = 5.0f
    const val INTERMEDIATE_BASE_PERCENT = 2.5f

    // ---- Beginner mode (no RIR): effort tap and rep-completion progression ----
    /** Estimated RIR stored for each one-tap answer. */
    const val EFFORT_EASY_RIR = 3f
    const val EFFORT_GOOD_RIR = 2f
    const val EFFORT_HARD_RIR = 0f
    /** Target RIR a beginner routine keeps internally (never shown) when it has none. */
    const val BEGINNER_TARGET_RIR = 2f
    /** Load step when every set reached the top of the rep range (the beginner rate). */
    const val BEGINNER_LOAD_STEP_PCT = 5f

    // ---- Profile ----
    const val AGE_MIN = 16
    const val AGE_MAX = 90

    /** Extra % awarded per unit of RIR surplus above target, capped below. */
    const val RIR_SURPLUS_BONUS_PER_UNIT = 0.5f
    const val RIR_SURPLUS_CAP = 3.0f

    // ---- Progressive Overload: Red state ----
    const val SINGLE_RED_REDUCTION_PERCENT = -15.0f
    const val DELOAD_REDUCTION_PERCENT = -20.0f
    const val DELOAD_VOLUME_MULTIPLIER = 0.7f

    /** Consecutive red flags required before a single reduction escalates to a full deload. */
    const val CONSECUTIVE_RED_FLAGS_FOR_DELOAD = 2

    /** Rows shown in the Readiness screen's "Recent readiness" list (one saved row per training day). */
    const val READINESS_HISTORY_ROWS = 14

    // ---- Progressive Overload: bodyweight (rep-based) ----
    /** Reps added per step on a Green/Yellow-met day. */
    const val BW_REP_STEP = 1

    /** RIR surplus (achieved - target) at or above which Green adds two steps instead of one. */
    const val BW_BONUS_REP_RIR_SURPLUS = 2.0f

    /** Single Red: reps are multiplied by this (-15%). */
    const val BW_RED_REP_FACTOR = 0.85f

    /** Deload (2+ reds): reps are multiplied by this (-20%). */
    const val BW_DELOAD_REP_FACTOR = 0.80f

    /** Suggested added load (kg) once a bodyweight exercise tops its rep range. */
    const val BW_SUGGESTED_ADDED_LOAD_KG = 2.5f

    // ---- History and personal records ----
    /** Epley is unreliable for long sets, so e1RM is not computed above this many reps. */
    const val E1RM_MAX_REPS = 15

    /** Weeks start on Monday (week helpers, charts). */
    val WEEK_START: java.time.DayOfWeek = java.time.DayOfWeek.MONDAY

    // ---- Body measurements and the Today dashboard ----
    const val WEIGHT_MIN_KG = 20.0
    const val WEIGHT_MAX_KG = 300.0
    const val BODY_FAT_MIN_PERCENT = 2.0
    const val BODY_FAT_MAX_PERCENT = 70.0
    const val WAIST_MIN_CM = 30.0
    const val WAIST_MAX_CM = 250.0

    /** Window for the measurement change and sparkline. */
    const val MEASUREMENT_TREND_DAYS = 30

    /** "Workouts per week" chart length. */
    const val DASHBOARD_WEEKS = 8

    /** Best-improver insight looks at this many days. */
    const val INSIGHT_IMPROVER_DAYS = 28

    /** "It has been N days" insight threshold. */
    const val INSIGHT_GAP_DAYS = 7

    /**
     * A Green day never raises load from a reference set whose known RIR was MORE than this far below target (strict).
     * Same gap as [SET_ADJUST_HARD_RIR_GAP], so the in-session prompt and the next session agree. A conservative design
     * default, not a cited value.
     */
    const val OVERSHOOT_HOLD_RIR_GAP = 1.0f

    // ---- Set adjust (suggest a new weight for the remaining sets from the set just logged) ----
    /** DOWN when the logged RIR is more than this far BELOW target (the same gap that makes readiness Red). */
    const val SET_ADJUST_HARD_RIR_GAP = 1.0f

    /** UP (Green only) when the logged RIR is at least this far ABOVE target. */
    const val SET_ADJUST_EASY_RIR_GAP = 2.0f
    const val SET_ADJUST_DOWN_PERCENT = -5.0f
    const val SET_ADJUST_UP_PERCENT = 2.5f

    /** Accepted suggestions per exercise per workout. */
    const val SET_ADJUST_MAX_STEPS = 2

    // ---- Prescription accuracy (how well the app's own prescriptions matched what the user logged) ----
    /** A set is a MISS when its RIR is strictly more than this far below target (same gap as the hold and set-adjust rules). */
    const val ACCURACY_MISS_RIR_GAP = OVERSHOOT_HOLD_RIR_GAP

    /** A set is EASY when its RIR is at least this far above target. */
    const val ACCURACY_EASY_RIR_GAP = SET_ADJUST_EASY_RIR_GAP

    /** The accuracy card and the calibration look at this many recent days / sessions. */
    const val ACCURACY_WINDOW_DAYS = 30

    /** The accuracy card stays hidden until this many scored sets exist (a handful of sets is noise). */
    const val ACCURACY_MIN_SETS = 20

    /** Calibration PUSH: extra Green percent when the last 2 sessions of an exercise were all EASY. Still capped by OVERLOAD_PERCENT_MAX. */
    const val CALIBRATION_PUSH_BONUS_PERCENT = 1.0f

    /** Calibration EASE: at least this share of scored sets MISS in each of the last 2 sessions holds the weight. */
    const val CALIBRATION_EASE_MISS_SHARE = 0.5f

    // ---- Long break (days since the previous session of THIS exercise) ----
    /** From this many days away, Green/Yellow hold last time's weight and reps (strength is roughly kept for 2-3 weeks). */
    const val LAYOFF_HOLD_DAYS = 14

    /** From this many days away, Green/Yellow take [LAYOFF_REDUCTION_PERCENT] off the weight. */
    const val LAYOFF_REDUCE_DAYS = 28
    const val LAYOFF_REDUCTION_PERCENT = -10.0f

    // ---- Plateau note (a note only; it never changes a prescription) ----

    /** The newest N scored sessions are compared with everything earlier. */
    const val PLATEAU_SESSIONS = 4

    /** Scored sessions (inside the look-back) needed before a plateau can be called. */
    const val PLATEAU_MIN_HISTORY = 6

    /** The newest sessions must beat the earlier best by at least this much (percent), or it is a plateau. */
    const val PLATEAU_MIN_GAIN_PERCENT = 1.0f

    /** Only sessions this recent count. */
    const val PLATEAU_LOOKBACK_DAYS = 120

    /** "Not now" hides the Workout note for that exercise this long. */
    const val PLATEAU_SNOOZE_DAYS = 28

    // ---- Starting weight (a suggestion for an exercise never done; the user still taps Use) ----

    /** Related lifts must have been trained inside this many days. */
    const val STARTING_LOOKBACK_DAYS = 90

    /** Conservative: the lowest related e1RM is scaled by this before turning it into a working weight. */
    const val STARTING_ESTIMATE_FACTOR = 0.8f

    /** Streak insight needs at least this many weeks. */
    const val INSIGHT_MIN_STREAK_WEEKS = 2

    /** Recent personal bests window and list length. */
    const val RECENT_PR_DAYS = 14
    const val RECENT_PR_LIMIT = 3

    // ---- Unfinished workouts ----
    /** A workout started less than this many hours ago can be resumed; older ones are saved or discarded. */
    const val RESUME_MAX_AGE_HOURS = 12

    // ---- Exercise library ----
    /** The seeded library must keep at least this many exercises (it only ever grows). */
    const val LIBRARY_MIN_SIZE = 160

    /** Per major muscle group, how many exercises each equipment profile must be able to do. */
    const val MIN_EXERCISES_PER_GROUP_BODYWEIGHT = 3
    const val MIN_EXERCISES_PER_GROUP_BANDS = 4
    const val MIN_EXERCISES_PER_GROUP_DUMBBELLS = 4
    const val MIN_EXERCISES_PER_GROUP_GYM = 8

    // ---- Custom exercises ----
    const val CUSTOM_NAME_MIN = 2
    const val CUSTOM_NAME_MAX = 40

    // ---- Warm-ups, plates and settings ----
    /** Warm-ups only for a working weight of at least this many kg. */
    const val WARMUP_MIN_WORKING_KG = 30.0

    /** Non-barbell warm-up steps lighter than this are dropped. */
    const val WARMUP_MIN_STEP_KG = 5.0

    /** The single "Empty bar" warm-up set. */
    const val WARMUP_EMPTY_BAR_REPS = 10

    /** (fraction of the working weight, reps), light to heavy. */
    val WARMUP_STEPS: List<Pair<Double, Int>> = listOf(0.40 to 8, 0.60 to 5, 0.80 to 3)

    /** Show the "Rounded to ..." note when the loadable weight differs from the computed one by more than this. */
    const val LOADABLE_NOTE_THRESHOLD_KG = 0.5f

    const val DEFAULT_BAR_KG = 20.0
    val BAR_WEIGHT_OPTIONS_KG: List<Double> = listOf(20.0, 15.0, 10.0)
    val DEFAULT_PLATES_KG: List<Double> = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25)

    /** The plate calculator's +/- stepper. */
    const val PLATE_TARGET_STEP_KG = 2.5

    // ---- Rounding ----
    /** Standard plate/dumbbell increment (kg) used to round recommended loads. */
    const val DEFAULT_WEIGHT_INCREMENT_KG = 1.25f

    /** Settings choices for the real weight step of dumbbells and of machines/cables (first = default). */
    val DUMBBELL_STEP_OPTIONS_KG: List<Float> = listOf(1.25f, 0.5f, 1f, 2f, 2.5f)
    val MACHINE_STEP_OPTIONS_KG: List<Float> = listOf(1.25f, 2.5f, 5f)

    // ---- Workout screen: rest timer ----
    /** Factory defaults for the two user-editable rest settings (AppSettings). */
    const val DEFAULT_REST_COMPOUND_SEC = 120
    const val DEFAULT_REST_ISOLATION_SEC = 90
    /** Settings stepper for those defaults: +/- 15 s within 0:30-5:00. */
    const val REST_SETTING_STEP_SEC = 15
    const val REST_SETTING_MIN_SEC = 30
    const val REST_SETTING_MAX_SEC = 300
    /** Rest dialog and in-app timer step. The lock-screen notification keeps its own +15 s (rest-notification spec). */
    const val REST_ADJUST_STEP_SEC = 5
    /** The rest notification keeps a single +15 s action (one tap from the lock screen). */
    const val REST_NOTIFICATION_ADD_SEC = 15
    /** Press-and-hold repeat: first repeat after the delay, then ~8 steps per second. */
    const val REST_HOLD_DELAY_MS = 400L
    const val REST_HOLD_REPEAT_MS = 125L
    /** Smallest running-timer total (the per-set dialog may go to 0 = "No rest"). */
    const val REST_MIN_SECONDS = REST_ADJUST_STEP_SEC
    const val REST_MAX_SECONDS = 600
    const val REST_NONE_SECONDS = 0 // "no rest after this set"

    // ---- Manual workout times ----
    const val MAX_WORKOUT_DURATION_HOURS = 6
    const val MIN_WORKOUT_DURATION_MINUTES = 1
    const val MAX_BACKDATE_DAYS = 30
    /** A manual end time may be this far in the future (phone clock skew). */
    const val WORKOUT_CLOCK_SKEW_MINUTES = 1

    // ---- Routine hard limits [H] (the editor and the AI routine checks share them; see Training principles below) ----
    /** [H] A routine and its day names. The AI path also needs the day count to equal daysPerWeek. */
    const val ROUTINE_NAME_MAX_LENGTH = 40
    /** [H] Items per day, a cardio item counts as one. */
    const val ROUTINE_MIN_EXERCISES_PER_DAY = 3
    const val ROUTINE_MAX_EXERCISES_PER_DAY = 8
    /** [H] Sets per strength exercise. */
    const val ROUTINE_MIN_SETS = 1
    const val ROUTINE_MAX_SETS = 5
    /** [H] 3 <= repRangeLow <= repRangeHigh <= 30, and the width (high - low) between 2 and 6 so progression has room. */
    const val ROUTINE_MIN_REPS = 3
    const val ROUTINE_MAX_REPS = 30
    const val ROUTINE_MIN_REP_WIDTH = 2
    const val ROUTINE_MAX_REP_WIDTH = 6
    /** [H] targetRir between 0 and this, in steps of [ROUTINE_RIR_STEP]. */
    const val ROUTINE_MAX_TARGET_RIR = 4.0f
    const val ROUTINE_RIR_STEP = 0.5f

    // ---- Routine builder limits and defaults ----
    const val BUILDER_MAX_DAYS = 7
    // The editor uses the SAME hard limits as the AI routine checks (see "Training principles" below).
    const val BUILDER_MAX_EXERCISES_PER_DAY = ROUTINE_MAX_EXERCISES_PER_DAY
    const val BUILDER_MAX_NAME_LENGTH = ROUTINE_NAME_MAX_LENGTH
    const val BUILDER_MIN_SETS = ROUTINE_MIN_SETS
    const val BUILDER_MAX_SETS = ROUTINE_MAX_SETS
    const val BUILDER_MIN_REPS = ROUTINE_MIN_REPS
    const val BUILDER_MAX_REPS = ROUTINE_MAX_REPS
    const val BUILDER_MAX_TARGET_RIR = ROUTINE_MAX_TARGET_RIR // step 0.5

    // New-exercise defaults: compound = 3 x 6-10 @ RIR 2.0, isolation = 3 x 10-15 @ RIR 1.0
    const val BUILDER_DEFAULT_SETS = 3
    const val BUILDER_COMPOUND_REPS_LOW = 6
    const val BUILDER_COMPOUND_REPS_HIGH = 10
    const val BUILDER_COMPOUND_RIR = 2.0f
    const val BUILDER_ISOLATION_REPS_LOW = 10
    const val BUILDER_ISOLATION_REPS_HIGH = 15
    const val BUILDER_ISOLATION_RIR = 1.0f

    // Routine home: exercise names shown on a day card before "+N more"
    const val ROUTINE_CARD_MAX_NAMES = 3

    // ---- Cardio (docs/training-principles.md 6b) ----
    const val CARDIO_MIN_MINUTES = 5
    const val CARDIO_MAX_ITEM_MINUTES = 60 // editor / routine hard cap per item
    const val CARDIO_MINUTES_STEP = 5
    const val CARDIO_DEFAULT_MINUTES = 20
    const val CARDIO_MAX_PER_DAY = 1
    /** Progression: +10 % of last minutes (rounded, at least +1), never above the cap or routine minutes x growth. */
    const val CARDIO_PROGRESSION_PCT = 0.10f
    const val CARDIO_MAX_MINUTES = 45
    const val CARDIO_MAX_GROWTH = 1.5f
    /** Red / deload: minutes x this factor and one effort level easier. */
    const val CARDIO_RED_FACTOR = 0.7f
    /** Every equipment profile must be able to do at least this many cardio exercises. */
    const val MIN_CARDIO_OPTIONS = 4
    const val CARDIO_MUSCLE_GROUP = "Cardio"
    const val CARDIO_EQUIPMENT_TYPE = "Cardio"

    // --- Routine folders ---
    /** A folder name is 1..this many characters after trimming. */
    const val FOLDER_NAME_MAX = 40
    /** A routine card's "Last done" shows "<n> days ago" up to this many days, then the date. */
    const val RELATIVE_DAYS_MAX = 13

    // --- "From my history" routine (local, no AI) ---
    /** Only workouts finished within this many days are offered, and the option is hidden when there are none. */
    const val HISTORY_ROUTINE_WINDOW_DAYS = 56
    /** How many workout names the user may combine into a routine. */
    const val HISTORY_ROUTINE_MIN_DAYS = 2
    const val HISTORY_ROUTINE_MAX_DAYS = 6

    // --- Routine generation progress bar (an ESTIMATE of time, not real progress; see GenerationProgress.kt) ---
    /** Typical time for one routine generation; the bar reaches [GENERATION_PROGRESS_TARGET] here. */
    const val GENERATION_EXPECTED_MS = 20_000L
    const val GENERATION_PROGRESS_TARGET = 0.90f
    /** After the expected time the bar creeps toward this and never reaches it; only success completes the bar. */
    const val GENERATION_PROGRESS_CEILING = 0.95f
    /** On success the bar animates to 100 % within this time, then the screen moves on. */
    const val GENERATION_FINISH_MS = 400

    // --- Demo mode (debug builds only): sample signals fed to the REAL readiness maths ---
    const val DEMO_BASELINE_RHR = 60
    const val DEMO_BASELINE_DAYS = 7
    const val DEMO_GREEN_RHR = 59
    const val DEMO_GREEN_RIR_DELTA = 0.5f
    const val DEMO_YELLOW_RHR = 63
    const val DEMO_YELLOW_RIR_DELTA = -0.5f
    const val DEMO_RED_RHR = 66
    const val DEMO_RED_RIR_DELTA = -1.5f
    /** Deload = the Red signals plus one earlier saved Red session, so today's Red makes two in a row. */
    const val DEMO_DELOAD_SAVED_RED_STREAK = 1

    // --- Non-functional requirement budgets (NFR evidence tests) ---
    /** NFR-01: the local readiness + overload maths for one session start must stay under this (p95, ms). */
    const val NFR_MATHS_BUDGET_MS = 50
    /** NFR-02: the pruned `recentWorkouts` part of the routine payload (chars / 4 approximation), in tokens. */
    const val NFR_HISTORY_TOKEN_BUDGET = 350
    /** final-audit 2.2: each main read path (History, progress, history pick, AI recent-two, routines + folders) with 500 workouts, median ms. */
    const val NFR_QUERY_BUDGET_MS = 100

    /** The AI gets this many attempts: the first answer, and ONE automatic repair after a structure failure. */
    const val MAX_GENERATION_ATTEMPTS = 2

    // --- Cloud AI client limits ---
    /** Token pruning (CLAUDE.md rule 1): routine generation sees exactly this many recent completed workouts. */
    const val AI_HISTORY_WORKOUTS = 2
    const val AI_CONNECT_TIMEOUT_SECONDS = 15L
    const val AI_WRITE_TIMEOUT_SECONDS = 30L
    /** A full routine is a long response; OkHttp's 10 s default read timeout would cut it off. */
    const val AI_READ_TIMEOUT_SECONDS = 90L
    const val AI_CALL_TIMEOUT_SECONDS = 120L
    /** Swap answer: one name and a short reason. */
    const val AI_MAX_TOKENS_SWAP = 4096
    /** A full multi-day routine as JSON needs far more room than a swap answer. */
    // The API proxy refuses max_tokens above 8192 (backend/proxy/src/validate.ts MAX_TOKENS_LIMIT): raise both together.
    const val AI_MAX_TOKENS_ROUTINE = 8192

    /** Debug-only AI evaluation: generations per fixed profile (12 profiles x 3 = 36 paid calls, more with repairs). */
    const val EVAL_RUNS_PER_PROFILE = 3

    /** Debug-only AI evaluation: pause between generations, to stay clear of the API rate limit. */
    const val EVAL_PAUSE_MS = 2_000L

    // ---- Training principles (docs/training-principles.md v0.5) ----
    // ONE constant per number. The routine prompt is BUILT from these and the local checks read them, so the prompt and
    // the checks can never disagree. [H] = hard rule (the routine is rejected), [S] = soft target (a gentle reminder).

    /** A beginner routine's items per day when the user is NEW, and their sets. */
    const val NEW_EXERCISES_PER_DAY_MIN = 3
    const val NEW_EXERCISES_PER_DAY_MAX = 5
    const val NEW_SETS_PER_EXERCISE = 2

    /** [S] Exercises per day. */
    const val BEGINNER_EXERCISES_PER_DAY_MIN = 4
    const val BEGINNER_EXERCISES_PER_DAY_MAX = 6
    const val INTERMEDIATE_EXERCISES_PER_DAY_MIN = 5
    const val INTERMEDIATE_EXERCISES_PER_DAY_MAX = 7
    /** [S] Hard sets per day (about 45-75 minutes). */
    const val BEGINNER_SETS_PER_DAY_MAX = 16
    const val INTERMEDIATE_SETS_PER_DAY_MAX = 20
    /** [S] Sets per exercise. */
    const val BEGINNER_SETS_PER_EXERCISE_MIN = 2
    const val BEGINNER_SETS_PER_EXERCISE_MAX = 3
    const val INTERMEDIATE_SETS_PER_EXERCISE_MIN = 3
    const val INTERMEDIATE_SETS_PER_EXERCISE_MAX = 4
    /** [S] Every major muscle group at least this many times a week when daysPerWeek >= [GROUP_TWICE_MIN_DAYS]. */
    const val GROUP_FREQUENCY_PER_WEEK = 2
    const val GROUP_TWICE_MIN_DAYS = 3
    /** [S] Beginners: at most this many technical barbell lifts per day. */
    const val BEGINNER_MAX_BARBELL_PER_DAY = 1
    /** [S] Core: this many core exercises on this many days of the first routine. */
    const val CORE_EXERCISES_PER_DAY_MIN = 1
    const val CORE_EXERCISES_PER_DAY_MAX = 2
    const val CORE_DAYS_PER_WEEK = 2

    /** [S] Weekly hard sets per muscle group (Chest, Back, Shoulders, Arms, Legs, Core): lower and upper bound. */
    const val VOLUME_HYPERTROPHY_BEGINNER_LOW = 8
    const val VOLUME_HYPERTROPHY_BEGINNER_HIGH = 12
    const val VOLUME_HYPERTROPHY_BEGINNER_LEGS_LOW = 10
    const val VOLUME_HYPERTROPHY_BEGINNER_LEGS_HIGH = 16
    const val VOLUME_HYPERTROPHY_BEGINNER_ARMS_LOW = 6
    const val VOLUME_HYPERTROPHY_BEGINNER_ARMS_HIGH = 12
    const val VOLUME_HYPERTROPHY_INTERMEDIATE_LOW = 12
    const val VOLUME_HYPERTROPHY_INTERMEDIATE_HIGH = 18
    const val VOLUME_HYPERTROPHY_INTERMEDIATE_LEGS_LOW = 14
    const val VOLUME_HYPERTROPHY_INTERMEDIATE_LEGS_HIGH = 22
    const val VOLUME_HYPERTROPHY_INTERMEDIATE_ARMS_LOW = 8
    const val VOLUME_HYPERTROPHY_INTERMEDIATE_ARMS_HIGH = 16
    const val VOLUME_STRENGTH_BEGINNER_LOW = 6
    const val VOLUME_STRENGTH_BEGINNER_HIGH = 10
    const val VOLUME_STRENGTH_INTERMEDIATE_LOW = 8
    const val VOLUME_STRENGTH_INTERMEDIATE_HIGH = 14
    const val VOLUME_GENERAL_BEGINNER_LOW = 6
    const val VOLUME_GENERAL_BEGINNER_HIGH = 10
    const val VOLUME_GENERAL_INTERMEDIATE_LOW = 8
    const val VOLUME_GENERAL_INTERMEDIATE_HIGH = 12
    /** PHYSICAL daily activity: the upper bounds are multiplied by this (about 20 % less), volume at the lower end. */
    const val PHYSICAL_VOLUME_FACTOR = 0.8f
    /** Reminder (never a rejection): a group under this share of the lower bound, or over this multiple of the upper. */
    const val VOLUME_REMINDER_LOW_SHARE = 0.5f
    const val VOLUME_REMINDER_HIGH_MULTIPLE = 1.5f

    /** [S] Rep ranges by goal. Compounds A (e.g. 6-10) or B (8-12); isolation A (10-15) or B (12-20). */
    const val HYPERTROPHY_COMPOUND_REPS_A_LOW = 6
    const val HYPERTROPHY_COMPOUND_REPS_A_HIGH = 10
    const val HYPERTROPHY_COMPOUND_REPS_B_LOW = 8
    const val HYPERTROPHY_COMPOUND_REPS_B_HIGH = 12
    const val HYPERTROPHY_ISOLATION_REPS_A_LOW = 10
    const val HYPERTROPHY_ISOLATION_REPS_A_HIGH = 15
    const val HYPERTROPHY_ISOLATION_REPS_B_LOW = 12
    const val HYPERTROPHY_ISOLATION_REPS_B_HIGH = 18
    const val STRENGTH_MAIN_REPS_LOW = 3
    const val STRENGTH_MAIN_REPS_HIGH = 6
    const val STRENGTH_COMPOUND_REPS_LOW = 5
    const val STRENGTH_COMPOUND_REPS_HIGH = 8
    const val STRENGTH_ISOLATION_REPS_LOW = 8
    const val STRENGTH_ISOLATION_REPS_HIGH = 12
    const val GENERAL_COMPOUND_REPS_LOW = 8
    const val GENERAL_COMPOUND_REPS_HIGH = 12
    const val GENERAL_ISOLATION_REPS_LOW = 10
    const val GENERAL_ISOLATION_REPS_HIGH = 15
    /** Bodyweight: easy variations 8-14 or 12-18, hard variations 5-10 or 6-12 (v0.5: fitted inside the width rule). */
    const val BODYWEIGHT_EASY_REPS_A_LOW = 8
    const val BODYWEIGHT_EASY_REPS_A_HIGH = 14
    const val BODYWEIGHT_EASY_REPS_B_LOW = 12
    const val BODYWEIGHT_EASY_REPS_B_HIGH = 18
    const val BODYWEIGHT_HARD_REPS_A_LOW = 5
    const val BODYWEIGHT_HARD_REPS_A_HIGH = 10
    const val BODYWEIGHT_HARD_REPS_B_LOW = 6
    const val BODYWEIGHT_HARD_REPS_B_HIGH = 12

    /** [S] Target RIR guidance (the app hides RIR from beginners but the routine still carries it). */
    const val RIR_BEGINNER_COMPOUND_LOW = 2.0f
    const val RIR_BEGINNER_COMPOUND_HIGH = 3.0f
    const val RIR_INTERMEDIATE_COMPOUND_LOW = 1.0f
    const val RIR_INTERMEDIATE_COMPOUND_HIGH = 2.0f
    const val RIR_BEGINNER_ISOLATION_LOW = 1.0f
    const val RIR_BEGINNER_ISOLATION_HIGH = 2.0f
    const val RIR_INTERMEDIATE_ISOLATION_LOW = 0.0f
    const val RIR_INTERMEDIATE_ISOLATION_HIGH = 2.0f
    const val RIR_STRENGTH_OTHER_BEGINNER = 2.0f
    const val RIR_GENERAL_INTERMEDIATE = 2.0f
    /** PHYSICAL daily activity: compounds at RIR 2-3, not lower. */
    const val RIR_PHYSICAL_COMPOUND_LOW = 2.0f
    const val RIR_PHYSICAL_COMPOUND_HIGH = 3.0f
    /** Users from this age on: prefer stable variations and the lower volume bound. */
    const val AGE_STABLE_VARIATIONS_FROM = 60

    /** [S] Cardio amounts the routine should aim for (the least the user can comply with). */
    const val CARDIO_GENERAL_ITEMS_PER_WEEK = 2
    const val CARDIO_GENERAL_MINUTES = 20
    const val CARDIO_HYPERTROPHY_ITEMS_PER_WEEK = 1
    const val CARDIO_STRENGTH_MAX_ITEMS_PER_WEEK = 1
    const val CARDIO_EASY_MINUTES_LOW = 10
    const val CARDIO_EASY_MINUTES_HIGH = 15
    const val CARDIO_MAX_HARD_PER_WEEK = 1

    // ---- Workout flex (remove / add / swap during a session) ----
    /** How long "Undo" stays available after removing an exercise that had no ticked sets. */
    const val REMOVE_UNDO_MS = 5000L
    /** An exercise ADDED during a session joins the routine with its ticked sets, clamped to this; 2 when none were ticked. */
    const val FLEX_ADDED_MIN_SETS = 1
    const val FLEX_ADDED_MAX_SETS = 5
    const val FLEX_ADDED_DEFAULT_SETS = 2

    // ---- Progress chart ----
    /** Above this many visible sessions the plain dots are hidden (line only); PR rings are always drawn. */
    const val CHART_MAX_DOTS = 60
    /** Ranges up to this many days get a tick about every week; up to the next one, one tick per month. */
    const val CHART_WEEKLY_MAX_DAYS = 31
    const val CHART_MONTHLY_MAX_DAYS = 190
    /** Longer ranges thin the month ticks so at most about this many are drawn (steps of 2, 3, ...). */
    const val CHART_MAX_MONTH_TICKS = 6
    /** A month tick is also drawn at the range start when the next month starts at least this many days later. */
    const val CHART_START_TICK_MIN_GAP_DAYS = 10
    const val CHART_Y_TICKS_MIN = 4
    const val CHART_Y_TICKS_MAX = 5
    /** Space added above and below the data so the line never touches the frame. */
    const val CHART_Y_PAD_FRACTION = 0.1

    // ---- Strong CSV import ----
    /** Workouts per database transaction while importing. */
    const val IMPORT_BATCH_SIZE = 50
    /** A workout whose Duration is missing or under a minute is stored as one minute long. */
    const val IMPORT_MIN_WORKOUT_SECONDS = 60
    const val IMPORT_LB_TO_KG = 0.45359237
    const val IMPORT_MILE_TO_METERS = 1609.344
    /** RIR from RPE: RIR = clamp(10 - RPE, 0, IMPORT_MAX_RIR). */
    const val IMPORT_MAX_RIR = 5.0

    // Swap: most candidate names offered to the AI / the "pick from a list" fallback
    const val MAX_SWAP_CANDIDATES = 20

    // ---- Account (google-signin spec addendum A1/A2). Must match the Firebase console password policy.
    const val PASSWORD_MIN_LENGTH = 8
    const val PASSWORD_REQUIRES_DIGIT = true
    /** Verify your email: seconds before Resend can be tapped again. */
    const val EMAIL_VERIFY_RESEND_COOLDOWN_SECONDS = 60
}
