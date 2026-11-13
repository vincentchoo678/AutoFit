package com.autofit.domain.routine

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.history.CompletedWorkout
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A folder on the Routine tab. [collapsed] is stored with the folder so it survives restarts. */
data class RoutineFolder(
    val id: Long,
    val name: String,
    val position: Int,
    val collapsed: Boolean
)

/** The result of checking a folder name; [Valid] carries the trimmed name to store. */
sealed interface FolderNameCheck {
    data class Valid(val name: String) : FolderNameCheck
    data object Empty : FolderNameCheck
    data object TooLong : FolderNameCheck
    data object Duplicate : FolderNameCheck
}

/**
 * Trimmed, 1..[AutoFitConstants.FOLDER_NAME_MAX] characters, unique among [existing] names ignoring case.
 * When renaming, leave the folder's own current name out of [existing].
 */
fun validateFolderName(name: String, existing: List<String>): FolderNameCheck {
    val trimmed = name.trim()
    return when {
        trimmed.isEmpty() -> FolderNameCheck.Empty
        trimmed.length > AutoFitConstants.FOLDER_NAME_MAX -> FolderNameCheck.TooLong
        existing.any { it.trim().equals(trimmed, ignoreCase = true) } -> FolderNameCheck.Duplicate
        else -> FolderNameCheck.Valid(trimmed)
    }
}

fun FolderNameCheck.message(): String? = when (this) {
    is FolderNameCheck.Valid -> null
    FolderNameCheck.Empty -> "Enter a name."
    FolderNameCheck.TooLong -> "Use ${AutoFitConstants.FOLDER_NAME_MAX} characters or fewer."
    FolderNameCheck.Duplicate -> "You already have a folder with that name."
}

/** What dropping a routine card on a target does. */
sealed interface DropAction {
    /** File the routine in [folderId]; null = "My routines" (no folder). */
    data class Move(val folderId: Long?) : DropAction

    /** Nothing happens (dropped on the folder it is already in). */
    data object NoOp : DropAction
}

/** Dropping on the routine's own folder (or no folder onto no folder) does nothing; anything else moves it. */
fun dropAction(routineFolderId: Long?, targetFolderId: Long?): DropAction =
    if (routineFolderId == targetFolderId) DropAction.NoOp else DropAction.Move(targetFolderId)

/** "Today", "Yesterday", "<n> days ago" up to 13 days, then "<d MMM>". Null time = "Not done yet". */
fun relativeDateText(
    lastMillis: Long?,
    nowMillis: Long,
    zone: ZoneId,
    locale: Locale = Locale.getDefault()
): String {
    if (lastMillis == null) return "Not done yet"
    val last = Instant.ofEpochMilli(lastMillis).atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val days = ChronoUnit.DAYS.between(last, today)
    return when {
        days <= 0 -> "Today" // also a clock-skewed future date
        days == 1L -> "Yesterday"
        days <= AutoFitConstants.RELATIVE_DAYS_MAX -> "$days days ago"
        else -> last.format(DateTimeFormatter.ofPattern("d MMM", locale))
    }
}

/**
 * The newest completion time per routine id. Quick workouts and imported ones carry no routine id, so they never count.
 */
fun lastDoneByRoutine(workouts: List<CompletedWorkout>): Map<Long, Long> =
    workouts.mapNotNull { w -> w.routineId?.let { id -> id to w.finishedAt.toEpochMilli() } }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, times) -> times.max() }
