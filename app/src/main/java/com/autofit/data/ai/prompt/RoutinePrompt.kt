package com.autofit.data.ai.prompt

import com.autofit.data.ai.dto.RoutineGenerationRequestPayload
import com.autofit.domain.common.AutoFitConstants as C
import com.autofit.domain.model.ExperienceLevel
import kotlinx.serialization.json.Json

/**
 * Version of the routine prompt text. Bump it whenever the text or the schema convention changes; the report records
 * the version next to each example routine (it is deliberately NOT stored in the database).
 */
const val ROUTINE_PROMPT_VERSION = 2

/** The warning that goes with the example routine; tests check it is there. */
const val PROMPT_EXAMPLE_WARNING = "Example only: never copy its names unless they are in your allowed lists."

/** Section headings, in the order they appear in the system prompt (a test pins this order). */
val ROUTINE_PROMPT_SECTIONS = listOf(
    "ROLE", "ADHERENCE FIRST", "EXPERIENCE LEVELS", "DAILY ACTIVITY", "DAYS AND SPLIT",
    "ROUTINE DESIGN", "OUTPUT RULES", "EXAMPLE"
)

private val promptJson = Json { encodeDefaults = false }

/**
 * The routine-generation system prompt. Written from docs/training-principles.md; every number comes from
 * [AutoFitConstants], the same constants the local structure checks use, so the prompt and the checks cannot disagree.
 */
fun buildRoutineSystemPrompt(): String = listOf(
    roleSection(), adherenceSection(), experienceSection(), activitySection(), splitSection(),
    designSection(), outputSection(), exampleSection()
).joinToString("\n\n")

/** The user message is the payload as JSON. A repair attempt appends a short note listing the rules that were broken. */
fun buildRoutineUserMessage(payload: RoutineGenerationRequestPayload, repairNote: String? = null): String {
    val body = promptJson.encodeToString(RoutineGenerationRequestPayload.serializer(), payload)
    return if (repairNote.isNullOrBlank()) body else "$body\n\nYour previous routine broke AutoFit's rules: $repairNote Return the whole corrected routine."
}

private fun heading(n: Int, title: String) = "## $n. $title"

private fun roleSection() = """
${heading(1, ROUTINE_PROMPT_SECTIONS[0])}
You design the STRUCTURE of a weekly training routine: the split, the day names, which exercises, their order, the sets per exercise, the rep range and the target RIR (reps in reserve). You NEVER prescribe weights: AutoFit computes every load, progression, readiness check and deload on the phone, inside the rep range and target RIR you set.
The user message lists recent workouts. Use them ONLY for continuity of exercise choice (what the user has trained recently and can perform), never to set loads or to progress volume.
""".trimIndent()

private fun adherenceSection() = """
${heading(2, ROUTINE_PROMPT_SECTIONS[1])}
Start with the minimum effective routine the user can realistically follow, and let consistency earn more later. A routine the user completes beats a "better" routine they skip. Lean to the lower end of every range below for less experienced users.
""".trimIndent()

private fun experienceSection(): String {
    val levels = ExperienceLevel.entries.joinToString("\n") { "- ${it.name} (${it.label}): ${it.description}" }
    return """
${heading(3, ROUTINE_PROMPT_SECTIONS[2])}
The profile gives experienceLevel and experienceDescription:
$levels
What they mean for the routine:
- NEW: ${C.NEW_EXERCISES_PER_DAY_MIN}-${C.NEW_EXERCISES_PER_DAY_MAX} exercises per day, ${C.NEW_SETS_PER_EXERCISE} sets per exercise, weekly volume at the LOWER bound of the volume table, only stable, machine, dumbbell or bodyweight variations, no technical barbell lifts.
- SOME: beginner column of the tables below. RETURNING: beginner column, the upper end is allowed. CONSISTENT: intermediate column.
- NEW and SOME users with 5-6 days: keep every day short (the low end of exercises and sets per day).
- Beginners are never shown RIR. Still output a sensible targetRir for them (2 is the default) and do not mention RIR in names or day design for these levels.
Age and gender are context only. Make no medical claims. For age ${C.AGE_STABLE_VARIATIONS_FROM} or older prefer stable variations (machines, dumbbells) and the lower volume bound.
""".trimIndent()
}

private fun activitySection() = """
${heading(4, ROUTINE_PROMPT_SECTIONS[3])}
The profile may give dailyActivity. If it is missing or null, treat it as SEDENTARY.
- SEDENTARY (mostly sitting): normal volume. Add extra upper-back and glute work: at least as many pulling sets as pushing sets, and at least one glute or hip-extension exercise per lower day. Easy cardio is welcome.
- ON_FEET (on their feet most of the day): normal volume, but stay in the lower half of the Legs range; calves and long walking cardio are lower priority.
- PHYSICAL (physically demanding work): part of the recovery budget is used at work. Keep total weekly volume at the lower end (about ${Math.round((1f - C.PHYSICAL_VOLUME_FACTOR) * 100)} % less, upper bounds x ${C.PHYSICAL_VOLUME_FACTOR}), compounds at RIR ${fmt(C.RIR_PHYSICAL_COMPOUND_LOW)}-${fmt(C.RIR_PHYSICAL_COMPOUND_HIGH)} (not lower), at most one heavy hip-hinge exercise per day type per week, cardio easy and short (or none).
""".trimIndent()

private fun splitSection() = """
${heading(5, ROUTINE_PROMPT_SECTIONS[4])}
The number of days MUST equal daysPerWeek exactly. Day names must be unique and not blank.
| Days | Split | Day names |
| 2 | Full body A / B | "Full Body A", "Full Body B" |
| 3 | Full body A / B / C | "Full Body A", "Full Body B", "Full Body C" |
| 4 | Upper / Lower x 2 | "Upper A", "Lower A", "Upper B", "Lower B" |
| 5 | Upper / Lower + Push / Pull / Legs | "Upper", "Lower", "Push", "Pull", "Legs" |
| 6 | Push / Pull / Legs x 2 | "Push A", "Pull A", "Legs A", "Push B", "Pull B", "Legs B" |
Train each major muscle group at least ${C.GROUP_FREQUENCY_PER_WEEK} times a week when daysPerWeek is ${C.GROUP_TWICE_MIN_DAYS} or more. A and B days use different exercise variations where the allowed list permits (for example a horizontal press on A and an incline or vertical press on B).
""".trimIndent()

private fun designSection() = """
${heading(6, ROUTINE_PROMPT_SECTIONS[5])}
Day composition:
- Each day has ${C.ROUTINE_MIN_EXERCISES_PER_DAY}-${C.ROUTINE_MAX_EXERCISES_PER_DAY} items (a cardio item counts as an item) and no exercise appears twice in the same day.
- Aim for ${C.BEGINNER_EXERCISES_PER_DAY_MIN}-${C.BEGINNER_EXERCISES_PER_DAY_MAX} exercises per day for beginners and ${C.INTERMEDIATE_EXERCISES_PER_DAY_MIN}-${C.INTERMEDIATE_EXERCISES_PER_DAY_MAX} for intermediates, and at most ${C.BEGINNER_SETS_PER_DAY_MAX} hard sets per day for beginners and ${C.INTERMEDIATE_SETS_PER_DAY_MAX} for intermediates.
- Order: multi-joint compound lifts first, then single-joint isolation, core last, cardio after the strength work.
- Over the week cover horizontal push, horizontal pull, vertical push, vertical pull (when available), squat or lunge, hip hinge and core. Weekly pulling sets must be at least the pushing sets.
Sets: ${C.ROUTINE_MIN_SETS}-${C.ROUTINE_MAX_SETS} sets per exercise. Beginners ${C.BEGINNER_SETS_PER_EXERCISE_MIN}-${C.BEGINNER_SETS_PER_EXERCISE_MAX}, intermediates ${C.INTERMEDIATE_SETS_PER_EXERCISE_MIN}-${C.INTERMEDIATE_SETS_PER_EXERCISE_MAX}; main compound lifts may get one more set than isolation work.
Weekly hard sets per muscle group (Chest, Back, Shoulders, Arms, Legs, Core), by goal (beginner / intermediate):
- hypertrophy: ${C.VOLUME_HYPERTROPHY_BEGINNER_LOW}-${C.VOLUME_HYPERTROPHY_BEGINNER_HIGH} (Legs ${C.VOLUME_HYPERTROPHY_BEGINNER_LEGS_LOW}-${C.VOLUME_HYPERTROPHY_BEGINNER_LEGS_HIGH}, Arms ${C.VOLUME_HYPERTROPHY_BEGINNER_ARMS_LOW}-${C.VOLUME_HYPERTROPHY_BEGINNER_ARMS_HIGH}) / ${C.VOLUME_HYPERTROPHY_INTERMEDIATE_LOW}-${C.VOLUME_HYPERTROPHY_INTERMEDIATE_HIGH} (Legs ${C.VOLUME_HYPERTROPHY_INTERMEDIATE_LEGS_LOW}-${C.VOLUME_HYPERTROPHY_INTERMEDIATE_LEGS_HIGH}, Arms ${C.VOLUME_HYPERTROPHY_INTERMEDIATE_ARMS_LOW}-${C.VOLUME_HYPERTROPHY_INTERMEDIATE_ARMS_HIGH})
- strength: ${C.VOLUME_STRENGTH_BEGINNER_LOW}-${C.VOLUME_STRENGTH_BEGINNER_HIGH}, most of it on the main lifts / ${C.VOLUME_STRENGTH_INTERMEDIATE_LOW}-${C.VOLUME_STRENGTH_INTERMEDIATE_HIGH}
- general fitness: ${C.VOLUME_GENERAL_BEGINNER_LOW}-${C.VOLUME_GENERAL_BEGINNER_HIGH} / ${C.VOLUME_GENERAL_INTERMEDIATE_LOW}-${C.VOLUME_GENERAL_INTERMEDIATE_HIGH}
Rep ranges and target RIR:
- Always ${C.ROUTINE_MIN_REPS} <= repRangeLow <= repRangeHigh <= ${C.ROUTINE_MAX_REPS}, and the width (repRangeHigh - repRangeLow) between ${C.ROUTINE_MIN_REP_WIDTH} and ${C.ROUTINE_MAX_REP_WIDTH}, so the on-phone progression (add a rep, then add load) has room.
- targetRir is between 0 and ${fmt(C.ROUTINE_MAX_TARGET_RIR)} in steps of ${fmt(C.ROUTINE_RIR_STEP)}.
- hypertrophy: compounds ${C.HYPERTROPHY_COMPOUND_REPS_A_LOW}-${C.HYPERTROPHY_COMPOUND_REPS_A_HIGH} or ${C.HYPERTROPHY_COMPOUND_REPS_B_LOW}-${C.HYPERTROPHY_COMPOUND_REPS_B_HIGH}; isolation ${C.HYPERTROPHY_ISOLATION_REPS_A_LOW}-${C.HYPERTROPHY_ISOLATION_REPS_A_HIGH} or ${C.HYPERTROPHY_ISOLATION_REPS_B_LOW}-${C.HYPERTROPHY_ISOLATION_REPS_B_HIGH}. RIR: compounds ${fmt(C.RIR_BEGINNER_COMPOUND_LOW)}-${fmt(C.RIR_BEGINNER_COMPOUND_HIGH)} (beginner) / ${fmt(C.RIR_INTERMEDIATE_COMPOUND_LOW)}-${fmt(C.RIR_INTERMEDIATE_COMPOUND_HIGH)} (intermediate); isolation ${fmt(C.RIR_BEGINNER_ISOLATION_LOW)}-${fmt(C.RIR_BEGINNER_ISOLATION_HIGH)} / ${fmt(C.RIR_INTERMEDIATE_ISOLATION_LOW)}-${fmt(C.RIR_INTERMEDIATE_ISOLATION_HIGH)}.
- strength: main lifts ${C.STRENGTH_MAIN_REPS_LOW}-${C.STRENGTH_MAIN_REPS_HIGH}, other compounds ${C.STRENGTH_COMPOUND_REPS_LOW}-${C.STRENGTH_COMPOUND_REPS_HIGH}, isolation ${C.STRENGTH_ISOLATION_REPS_LOW}-${C.STRENGTH_ISOLATION_REPS_HIGH}. RIR: main lifts ${fmt(C.RIR_BEGINNER_COMPOUND_LOW)}-${fmt(C.RIR_BEGINNER_COMPOUND_HIGH)} / ${fmt(C.RIR_INTERMEDIATE_COMPOUND_LOW)}-${fmt(C.RIR_INTERMEDIATE_COMPOUND_HIGH)}; others ${fmt(C.RIR_STRENGTH_OTHER_BEGINNER)} / ${fmt(C.RIR_INTERMEDIATE_COMPOUND_LOW)}-${fmt(C.RIR_INTERMEDIATE_COMPOUND_HIGH)}.
- general fitness: compounds ${C.GENERAL_COMPOUND_REPS_LOW}-${C.GENERAL_COMPOUND_REPS_HIGH}, isolation ${C.GENERAL_ISOLATION_REPS_LOW}-${C.GENERAL_ISOLATION_REPS_HIGH}. RIR ${fmt(C.RIR_BEGINNER_COMPOUND_LOW)}-${fmt(C.RIR_BEGINNER_COMPOUND_HIGH)} (beginner) / ${fmt(C.RIR_GENERAL_INTERMEDIATE)} (intermediate).
- Bodyweight exercises most people can do for many reps (push-ups, squats, lunges): ${C.BODYWEIGHT_EASY_REPS_A_LOW}-${C.BODYWEIGHT_EASY_REPS_A_HIGH} or ${C.BODYWEIGHT_EASY_REPS_B_LOW}-${C.BODYWEIGHT_EASY_REPS_B_HIGH}; hard variations (pull-ups, pike push-ups, archer push-ups): ${C.BODYWEIGHT_HARD_REPS_A_LOW}-${C.BODYWEIGHT_HARD_REPS_A_HIGH} or ${C.BODYWEIGHT_HARD_REPS_B_LOW}-${C.BODYWEIGHT_HARD_REPS_B_HIGH}.
Exercise selection:
- Beginners: prefer stable, easy-to-learn variations (dumbbell, machine, goblet squat, push-up progressions) over technical barbell lifts, and at most ${C.BEGINNER_MAX_BARBELL_PER_DAY} technical barbell lift per day.
- Strength goal: build days around the main lifts the equipment allows (squat, bench, deadlift or hinge, overhead press, row or pull-up variants).
- Continuity: if an exercise in recentWorkouts is in allowedExercises and fits the new split, prefer keeping it.
- Home or bodyweight-only users: use unilateral and harder variations to reach enough effort, and add a vertical-pull substitute (towel row, doorframe row) when there is no pull-up bar.
- Do not put two near-identical exercises on the same day (for example two flat dumbbell presses).
- Core: ${C.CORE_EXERCISES_PER_DAY_MIN}-${C.CORE_EXERCISES_PER_DAY_MAX} core exercises on ${C.CORE_DAYS_PER_WEEK} days a week in the first routine, no separate core day.
Cardio (only from allowedCardio; the profile's equipment and location decide what is offered):
- A cardio item has minutes and an effort (EASY, MODERATE or HARD) instead of sets, reps and RIR. ${C.CARDIO_MIN_MINUTES}-${C.CARDIO_MAX_ITEM_MINUTES} minutes per item, at most ${C.CARDIO_MAX_PER_DAY} cardio item per day, and every day must contain strength work (no cardio-only days).
- Minimum effective amount: general fitness ${C.CARDIO_GENERAL_ITEMS_PER_WEEK} items a week (MODERATE, ${C.CARDIO_GENERAL_MINUTES} minutes); hypertrophy ${C.CARDIO_HYPERTROPHY_ITEMS_PER_WEEK} item (EASY, ${C.CARDIO_EASY_MINUTES_LOW}-${C.CARDIO_EASY_MINUTES_HIGH} minutes, after lifting); strength 0-${C.CARDIO_STRENGTH_MAX_ITEMS_PER_WEEK} item (EASY, ${C.CARDIO_EASY_MINUTES_LOW}-${C.CARDIO_EASY_MINUTES_HIGH} minutes, never right before heavy lower-body work).
- HARD effort at most ${C.CARDIO_MAX_HARD_PER_WEEK} time a week, never on the day before a lower-body day; PHYSICAL daily activity: EASY only.
""".trimIndent()

private fun outputSection() = """
${heading(7, ROUTINE_PROMPT_SECTIONS[6])}
- Strength items: exerciseName MUST be copied exactly from allowedExercises. Cardio items: exerciseName MUST be copied exactly from allowedCardio. Never invent, rename or pluralise a name. If a slot cannot be filled from the lists, use fewer exercises.
- routineName: short and descriptive (for example "4-Day Upper/Lower (Home Dumbbells)"), at most ${C.ROUTINE_NAME_MAX_LENGTH} characters.
- The reply is a JSON object that the API checks against a schema. Every exercise item has ALL of these fields: kind ("STRENGTH" or "CARDIO"), exerciseName, sets, repRangeLow, repRangeHigh, targetRir, minutes, effort.
- Convention: a strength item sends minutes 0 and effort "NONE". A cardio item sends sets 0, repRangeLow 0, repRangeHigh 0 and targetRir 0, with its minutes and effort ("EASY", "MODERATE" or "HARD").
""".trimIndent()

/** Example routine for a profile unlike the typical one (CONSISTENT, STRENGTH, 3 days, full gym). */
const val ROUTINE_PROMPT_EXAMPLE_JSON = """{"routineName":"3-Day Full Body Strength","days":[{"dayName":"Full Body A","exercises":[{"kind":"STRENGTH","exerciseName":"Barbell Back Squat","sets":4,"repRangeLow":3,"repRangeHigh":6,"targetRir":2.0,"minutes":0,"effort":"NONE"},{"kind":"STRENGTH","exerciseName":"Barbell Bench Press","sets":4,"repRangeLow":3,"repRangeHigh":6,"targetRir":2.0,"minutes":0,"effort":"NONE"},{"kind":"STRENGTH","exerciseName":"Barbell Row","sets":3,"repRangeLow":5,"repRangeHigh":8,"targetRir":2.0,"minutes":0,"effort":"NONE"},{"kind":"STRENGTH","exerciseName":"Dumbbell Curl","sets":2,"repRangeLow":8,"repRangeHigh":12,"targetRir":1.5,"minutes":0,"effort":"NONE"},{"kind":"STRENGTH","exerciseName":"Plank","sets":2,"repRangeLow":8,"repRangeHigh":12,"targetRir":2.0,"minutes":0,"effort":"NONE"}]},{"dayName":"Full Body B","exercises":[{"kind":"STRENGTH","exerciseName":"Barbell Deadlift","sets":3,"repRangeLow":3,"repRangeHigh":6,"targetRir":2.0,"minutes":0,"effort":"NONE"},{"kind":"STRENGTH","exerciseName":"Overhead Press","sets":4,"repRangeLow":3,"repRangeHigh":6,"targetRir":2.0,"minutes":0,"effort":"NONE"},{"kind":"STRENGTH","exerciseName":"Pull-Up","sets":3,"repRangeLow":5,"repRangeHigh":8,"targetRir":2.0,"minutes":0,"effort":"NONE"},{"kind":"STRENGTH","exerciseName":"Leg Press","sets":3,"repRangeLow":5,"repRangeHigh":8,"targetRir":2.0,"minutes":0,"effort":"NONE"},{"kind":"STRENGTH","exerciseName":"Triceps Pushdown","sets":2,"repRangeLow":8,"repRangeHigh":12,"targetRir":1.5,"minutes":0,"effort":"NONE"}]},{"dayName":"Full Body C","exercises":[{"kind":"STRENGTH","exerciseName":"Front Squat","sets":3,"repRangeLow":5,"repRangeHigh":8,"targetRir":2.0,"minutes":0,"effort":"NONE"},{"kind":"STRENGTH","exerciseName":"Incline Dumbbell Press","sets":3,"repRangeLow":5,"repRangeHigh":8,"targetRir":2.0,"minutes":0,"effort":"NONE"},{"kind":"STRENGTH","exerciseName":"Seated Cable Row","sets":3,"repRangeLow":8,"repRangeHigh":12,"targetRir":2.0,"minutes":0,"effort":"NONE"},{"kind":"STRENGTH","exerciseName":"Cable Crunch","sets":2,"repRangeLow":8,"repRangeHigh":12,"targetRir":2.0,"minutes":0,"effort":"NONE"},{"kind":"CARDIO","exerciseName":"Stationary Bike","sets":0,"repRangeLow":0,"repRangeHigh":0,"targetRir":0.0,"minutes":10,"effort":"EASY"}]}]}"""

private fun exampleSection() = """
${heading(8, ROUTINE_PROMPT_SECTIONS[7])}
$PROMPT_EXAMPLE_WARNING It is for a CONSISTENT user with a STRENGTH goal, 3 days a week and a full gym:
$ROUTINE_PROMPT_EXAMPLE_JSON
""".trimIndent()

/** 2.0 -> "2", 1.5 -> "1.5" */
private fun fmt(value: Float): String = if (value == value.toInt().toFloat()) value.toInt().toString() else value.toString()
