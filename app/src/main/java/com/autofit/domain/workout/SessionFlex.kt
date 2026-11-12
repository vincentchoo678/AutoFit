package com.autofit.domain.workout

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.CardioEffort
import com.autofit.domain.model.CardioResult
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import com.autofit.domain.routine.RoutineIssue
import com.autofit.domain.routine.defaultRoutineExercise
import com.autofit.domain.routine.message
import com.autofit.domain.routine.validateRoutine

// Workout flex: the user removes / adds / swaps exercises DURING a session, then chooses to keep the routine or update
// it. All local and pure. This is the user editing their own template by hand, NOT an AI adherence revision.

/**
 * One exercise of the live session. [templateName] is the routine item it fills: its own name when it is the planned
 * exercise, the ORIGINAL exercise's name when it was swapped in, null when it was added.
 */
data class SessionEntry(val exerciseId: Long, val name: String, val templateName: String?)

/**
 * The part of an in-progress session that is not in the database: which exercises it currently has (so a removal,
 * add or swap survives process death and Resume) and the routine day as it was when the session started (so a
 * routine edited meanwhile is detected). Persisted by a [SessionFlexStore]; no table.
 */
data class SessionFlexState(
    val workoutId: Long,
    /** Null for a quick workout: nothing to update, so no card. */
    val routineId: Long?,
    val dayName: String,
    /** The routine day at session start. Empty for quick workouts. */
    val snapshot: List<RoutineExercise>,
    /** The session's exercises in order, removed ones already gone. */
    val entries: List<SessionEntry>
)

/** Single slot (the latest workout): only one unfinished workout can exist, so nothing accumulates. */
interface SessionFlexStore {
    suspend fun load(workoutId: Long): SessionFlexState?
    suspend fun save(state: SessionFlexState)
    suspend fun clear(workoutId: Long)
}

object NoSessionFlexStore : SessionFlexStore {
    override suspend fun load(workoutId: Long): SessionFlexState? = null
    override suspend fun save(state: SessionFlexState) = Unit
    override suspend fun clear(workoutId: Long) = Unit
}

// ---------------------------------------------------------------------------------------------- diff

sealed interface TemplateChange {
    data class Removed(val name: String) : TemplateChange
    data class Added(val name: String) : TemplateChange
    data class Swapped(val from: String, val to: String) : TemplateChange
}

/**
 * Exercise-level difference between the routine day at start and the session now. Reordering and set-level edits
 * are not exercise-level, so they never show up here. Order of the result: removed, swapped, added.
 */
fun templateDiff(snapshot: List<RoutineExercise>, entries: List<SessionEntry>): List<TemplateChange> {
    val removed = mutableListOf<TemplateChange>()
    val swapped = mutableListOf<TemplateChange>()
    for (item in snapshot) {
        val filling = entries.firstOrNull { it.templateName.equals(item.exerciseName, ignoreCase = true) }
        // Removed, then added back by name: the routine item is effectively still there.
        val restored = filling == null &&
            entries.any { it.templateName == null && it.name.equals(item.exerciseName, ignoreCase = true) }
        when {
            restored -> Unit
            filling == null -> removed += TemplateChange.Removed(item.exerciseName)
            !filling.name.equals(item.exerciseName, ignoreCase = true) -> swapped += TemplateChange.Swapped(item.exerciseName, filling.name)
        }
    }
    val snapshotNames = snapshot.map { it.exerciseName.lowercase() }.toSet()
    val added = entries
        .filter { it.templateName == null && it.name.lowercase() !in snapshotNames }
        .map { TemplateChange.Added(it.name) }
    return removed + swapped + added
}

/** "Removed: Cable Fly", "Added: Dumbbell Curl", "Swapped: Barbell Row -> Seated Row". */
fun TemplateChange.text(): String = when (this) {
    is TemplateChange.Removed -> "Removed: $name"
    is TemplateChange.Added -> "Added: $name"
    is TemplateChange.Swapped -> "Swapped: $from -> $to"
}

// ---------------------------------------------------------------------------------------------- apply

/** What the session logged for an exercise that was ADDED, used to give it sensible template defaults. */
data class AddedInfo(val master: MasterExercise, val tickedSets: Int, val cardio: CardioResult?)

sealed interface TemplateUpdate {
    data class Ready(val routine: GeneratedRoutine) : TemplateUpdate

    /** The update would break the routine editor's rules; only "Keep original" stays available. */
    data class Blocked(val reason: String) : TemplateUpdate
}

/**
 * Applies the changes to ONE day of [routine] (matched by [dayName]); every other day, the name and everything else are
 * kept as they are. Swapped keeps the old item's position, sets, rep range and target RIR (never a weight: routines
 * hold none). Added is appended with sets = ticked working sets clamped 1-5 (2 if none) and the editor's defaults; a cardio
 * item takes the logged minutes (clamped) and effort. The result must pass the routine editor's validation for that
 * day, otherwise [TemplateUpdate.Blocked]: nothing is silently fixed.
 */
fun applyTemplateUpdate(
    routine: GeneratedRoutine,
    dayName: String,
    changes: List<TemplateChange>,
    added: Map<String, AddedInfo>
): TemplateUpdate {
    val dayIndex = routine.days.indexOfFirst { it.dayName == dayName }
    if (dayIndex < 0) return TemplateUpdate.Blocked("This routine day no longer exists.")
    val day = routine.days[dayIndex]

    val removedNames = changes.filterIsInstance<TemplateChange.Removed>().map { it.name.lowercase() }.toSet()
    val swaps = changes.filterIsInstance<TemplateChange.Swapped>().associateBy { it.from.lowercase() }

    val kept = day.exercises.mapNotNull { item ->
        val key = item.exerciseName.lowercase()
        when {
            key in removedNames -> null
            key in swaps -> item.copy(exerciseName = swaps.getValue(key).to) // position, sets, reps, RIR stay
            else -> item
        }
    }
    val appended = changes.filterIsInstance<TemplateChange.Added>().mapNotNull { change ->
        val info = added[change.name.lowercase()] ?: return@mapNotNull null
        newTemplateItem(info)
    }
    val newDay = RoutineDay(day.dayName, kept + appended)
    val updated = routine.copy(days = routine.days.mapIndexed { i, d -> if (i == dayIndex) newDay else d })

    // Only this day's problems count: other days are not being changed.
    val issues = validateRoutine(updated).filter { it.dayIndex == dayIndex }
    if (issues.isNotEmpty()) return TemplateUpdate.Blocked(issues.first().reasonText())
    return TemplateUpdate.Ready(updated)
}

private fun RoutineIssue.reasonText(): String = when (this) {
    is RoutineIssue.NoStrengthWork -> "A day needs at least one strength exercise."
    else -> message()
}

private fun newTemplateItem(info: AddedInfo): RoutineExercise {
    val base = defaultRoutineExercise(info.master)
    return if (info.master.isCardio) {
        base.copy(
            minutes = (info.cardio?.minutes ?: base.minutes)
                .coerceIn(AutoFitConstants.CARDIO_MIN_MINUTES, AutoFitConstants.CARDIO_MAX_ITEM_MINUTES),
            effort = info.cardio?.effort ?: CardioEffort.EASY
        )
    } else {
        base.copy(
            sets = if (info.tickedSets <= 0) AutoFitConstants.FLEX_ADDED_DEFAULT_SETS
            else info.tickedSets.coerceIn(AutoFitConstants.FLEX_ADDED_MIN_SETS, AutoFitConstants.FLEX_ADDED_MAX_SETS)
        )
    }
}

// ---------------------------------------------------------------------------------------------- card decision

sealed interface FlexCardDecision {
    /** No card: quick workout, nothing exercise-level changed, or the routine moved on. */
    data object Hidden : FlexCardDecision

    data class Show(val changes: List<TemplateChange>, val update: TemplateUpdate) : FlexCardDecision
}

/**
 * Whether the summary shows "You changed today's workout". Skipped when the workout had no routine, nothing
 * exercise-level changed, or the routine or its day is gone or no longer equals the snapshot taken at session start.
 */
fun decideFlexCard(
    state: SessionFlexState?,
    currentRoutine: GeneratedRoutine?,
    added: Map<String, AddedInfo>
): FlexCardDecision {
    if (state == null || state.routineId == null || currentRoutine == null) return FlexCardDecision.Hidden
    val changes = templateDiff(state.snapshot, state.entries)
    if (changes.isEmpty()) return FlexCardDecision.Hidden
    val currentDay = currentRoutine.days.firstOrNull { it.dayName == state.dayName } ?: return FlexCardDecision.Hidden
    if (currentDay.exercises != state.snapshot) return FlexCardDecision.Hidden // edited after the session started
    return FlexCardDecision.Show(changes, applyTemplateUpdate(currentRoutine, state.dayName, changes, added))
}
