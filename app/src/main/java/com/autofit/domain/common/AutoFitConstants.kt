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

    /** Extra % awarded per unit of RIR surplus above target, capped below. */
    const val RIR_SURPLUS_BONUS_PER_UNIT = 0.5f
    const val RIR_SURPLUS_CAP = 3.0f

    // ---- Progressive Overload: Red state ----
    const val SINGLE_RED_REDUCTION_PERCENT = -15.0f
    const val DELOAD_REDUCTION_PERCENT = -20.0f
    const val DELOAD_VOLUME_MULTIPLIER = 0.7f

    /** Consecutive red flags required before a single reduction escalates to a full deload. */
    const val CONSECUTIVE_RED_FLAGS_FOR_DELOAD = 2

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

    // ---- Routine builder limits and defaults ----
    const val BUILDER_MAX_DAYS = 7
    const val BUILDER_MAX_EXERCISES_PER_DAY = 12
    const val BUILDER_MAX_NAME_LENGTH = 40
    const val BUILDER_MIN_SETS = 1
    const val BUILDER_MAX_SETS = 10
    const val BUILDER_MIN_REPS = 1
    const val BUILDER_MAX_REPS = 50
    const val BUILDER_MAX_TARGET_RIR = 5.0f // step 0.5, same range as the Readiness steppers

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

    // Swap: most candidate names offered to the AI / the "pick from a list" fallback
    const val MAX_SWAP_CANDIDATES = 20
}
