package com.autofit.domain.routine

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.DailyActivity
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.ProgressionTier
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.UserProfile
import kotlin.math.ceil

// Gentle reminders from the SOFT targets [S] of docs/training-principles.md that can be checked on the phone.
// They only inform ("A few gentle reminders" on the routine and in the editor); they never block a save or a routine.

enum class ReminderKind { LOW_VOLUME, HIGH_VOLUME, SETS_PER_DAY, EXERCISES_PER_DAY, COMPOUND_ORDER, PULL_VS_PUSH, CARDIO_AMOUNT }

data class Reminder(val kind: ReminderKind, val message: String)

/** Weekly hard sets for one muscle group: the target range. */
data class VolumeRange(val low: Int, val high: Int)

/** The library's six strength groups (cardio is not one of them). */
val STRENGTH_MUSCLE_GROUPS = listOf("Chest", "Back", "Shoulders", "Arms", "Legs", "Core")

/**
 * Weekly hard-set target for [group] (principles section 4). For a PHYSICAL daily activity the UPPER bound is multiplied
 * by [AutoFitConstants.PHYSICAL_VOLUME_FACTOR] (about 20 % less); the lower bound stays, so a routine can sit at it.
 */
fun weeklyVolumeRange(goal: TrainingGoal, tier: ProgressionTier, group: String, physical: Boolean): VolumeRange {
    val beginner = tier == ProgressionTier.BEGINNER
    val base = when (goal) {
        TrainingGoal.HYPERTROPHY -> when (group) {
            "Legs" -> if (beginner) VolumeRange(AutoFitConstants.VOLUME_HYPERTROPHY_BEGINNER_LEGS_LOW, AutoFitConstants.VOLUME_HYPERTROPHY_BEGINNER_LEGS_HIGH)
            else VolumeRange(AutoFitConstants.VOLUME_HYPERTROPHY_INTERMEDIATE_LEGS_LOW, AutoFitConstants.VOLUME_HYPERTROPHY_INTERMEDIATE_LEGS_HIGH)
            "Arms" -> if (beginner) VolumeRange(AutoFitConstants.VOLUME_HYPERTROPHY_BEGINNER_ARMS_LOW, AutoFitConstants.VOLUME_HYPERTROPHY_BEGINNER_ARMS_HIGH)
            else VolumeRange(AutoFitConstants.VOLUME_HYPERTROPHY_INTERMEDIATE_ARMS_LOW, AutoFitConstants.VOLUME_HYPERTROPHY_INTERMEDIATE_ARMS_HIGH)
            else -> if (beginner) VolumeRange(AutoFitConstants.VOLUME_HYPERTROPHY_BEGINNER_LOW, AutoFitConstants.VOLUME_HYPERTROPHY_BEGINNER_HIGH)
            else VolumeRange(AutoFitConstants.VOLUME_HYPERTROPHY_INTERMEDIATE_LOW, AutoFitConstants.VOLUME_HYPERTROPHY_INTERMEDIATE_HIGH)
        }
        TrainingGoal.STRENGTH ->
            if (beginner) VolumeRange(AutoFitConstants.VOLUME_STRENGTH_BEGINNER_LOW, AutoFitConstants.VOLUME_STRENGTH_BEGINNER_HIGH)
            else VolumeRange(AutoFitConstants.VOLUME_STRENGTH_INTERMEDIATE_LOW, AutoFitConstants.VOLUME_STRENGTH_INTERMEDIATE_HIGH)
        TrainingGoal.GENERAL_FITNESS ->
            if (beginner) VolumeRange(AutoFitConstants.VOLUME_GENERAL_BEGINNER_LOW, AutoFitConstants.VOLUME_GENERAL_BEGINNER_HIGH)
            else VolumeRange(AutoFitConstants.VOLUME_GENERAL_INTERMEDIATE_LOW, AutoFitConstants.VOLUME_GENERAL_INTERMEDIATE_HIGH)
    }
    return if (physical) base.copy(high = ceil(base.high * AutoFitConstants.PHYSICAL_VOLUME_FACTOR).toInt().coerceAtLeast(base.low)) else base
}

/** Weekly strength sets per group, from the library info (items whose name is not in [infoByName] are not counted). */
fun weeklySetsByGroup(routine: GeneratedRoutine, infoByName: Map<String, MasterExercise>): Map<String, Int> {
    val info = infoByName.mapKeys { it.key.lowercase() }
    val totals = STRENGTH_MUSCLE_GROUPS.associateWith { 0 }.toMutableMap()
    routine.days.flatMap { it.exercises }.filter { !it.isCardio }.forEach { e ->
        val group = info[e.exerciseName.lowercase()]?.primaryMuscleGroup ?: return@forEach
        if (group in totals) totals[group] = totals.getValue(group) + e.sets
    }
    return totals
}

/**
 * Soft-target reminders for [routine], most important first. Empty when every target is met. [infoByName] gives each
 * exercise's muscle group and compound flag (a name missing from it is skipped by the checks that need it).
 */
fun routineReminders(routine: GeneratedRoutine, profile: UserProfile, infoByName: Map<String, MasterExercise>): List<Reminder> {
    val reminders = mutableListOf<Reminder>()
    val info = infoByName.mapKeys { it.key.lowercase() }
    val tier = profile.experienceLevel.progressionTier()
    val beginner = tier == ProgressionTier.BEGINNER
    val physical = profile.dailyActivity == DailyActivity.PHYSICAL

    // 1. Weekly volume per muscle group: a reminder only when well under half the lower bound or over 1.5x the upper.
    val weekly = weeklySetsByGroup(routine, infoByName)
    val low = mutableListOf<String>()
    val high = mutableListOf<String>()
    STRENGTH_MUSCLE_GROUPS.forEach { group ->
        val range = weeklyVolumeRange(profile.primaryGoal, tier, group, physical)
        val sets = weekly.getValue(group)
        if (sets < range.low * AutoFitConstants.VOLUME_REMINDER_LOW_SHARE) low += "$group ($sets, aim for ${range.low}-${range.high})"
        if (sets > range.high * AutoFitConstants.VOLUME_REMINDER_HIGH_MULTIPLE) high += "$group ($sets, aim for ${range.low}-${range.high})"
    }
    if (low.isNotEmpty()) reminders += Reminder(ReminderKind.LOW_VOLUME, "Low weekly sets: ${low.joinToString("; ")}.")
    if (high.isNotEmpty()) reminders += Reminder(ReminderKind.HIGH_VOLUME, "High weekly sets: ${high.joinToString("; ")}.")

    // 2. Hard sets per day (about 45-75 minutes).
    val maxSetsPerDay = if (beginner) AutoFitConstants.BEGINNER_SETS_PER_DAY_MAX else AutoFitConstants.INTERMEDIATE_SETS_PER_DAY_MAX
    val longDays = routine.days.filter { day -> day.exercises.filter { !it.isCardio }.sumOf { it.sets } > maxSetsPerDay }
    if (longDays.isNotEmpty()) {
        reminders += Reminder(
            ReminderKind.SETS_PER_DAY,
            "${longDays.joinToString { "\"${it.dayName}\"" }} ${if (longDays.size == 1) "has" else "have"} more than $maxSetsPerDay sets, which is a long session for your level."
        )
    }

    // 3. Exercises per day for the experience level (NEW has its own, shorter range).
    val (minEx, maxEx) = when {
        profile.experienceLevel == ExperienceLevel.NEW -> AutoFitConstants.NEW_EXERCISES_PER_DAY_MIN to AutoFitConstants.NEW_EXERCISES_PER_DAY_MAX
        beginner -> AutoFitConstants.BEGINNER_EXERCISES_PER_DAY_MIN to AutoFitConstants.BEGINNER_EXERCISES_PER_DAY_MAX
        else -> AutoFitConstants.INTERMEDIATE_EXERCISES_PER_DAY_MIN to AutoFitConstants.INTERMEDIATE_EXERCISES_PER_DAY_MAX
    }
    val offRange = routine.days.filter { it.exercises.isNotEmpty() && it.exercises.size !in minEx..maxEx }
    if (offRange.isNotEmpty()) {
        reminders += Reminder(
            ReminderKind.EXERCISES_PER_DAY,
            "${offRange.joinToString { "\"${it.dayName}\"" }}: about $minEx-$maxEx exercises a day suits your level."
        )
    }

    // 4. Compound lifts before isolation work (a compound after an isolation exercise on the same day).
    val badOrder = routine.days.filter { day ->
        val strength = day.exercises.filter { !it.isCardio }.mapNotNull { info[it.exerciseName.lowercase()] }
        val firstIsolation = strength.indexOfFirst { !it.isCompound }
        firstIsolation >= 0 && strength.drop(firstIsolation).any { it.isCompound }
    }
    if (badOrder.isNotEmpty()) {
        reminders += Reminder(
            ReminderKind.COMPOUND_ORDER,
            "${badOrder.joinToString { "\"${it.dayName}\"" }}: do the big compound lifts first, then isolation work."
        )
    }

    // 5. Pulling at least as much as pushing (Back vs Chest + Shoulders as the proxy).
    val pull = weekly.getValue("Back")
    val push = weekly.getValue("Chest") + weekly.getValue("Shoulders")
    if (push > 0 && pull < push) {
        reminders += Reminder(ReminderKind.PULL_VS_PUSH, "Back sets ($pull) are fewer than chest and shoulder sets ($push). Aim for at least as much pulling as pushing.")
    }

    // 6. Cardio amount for the goal (the least the user can comply with).
    val cardioItems = routine.days.flatMap { it.exercises }.count { it.isCardio }
    when (profile.primaryGoal) {
        TrainingGoal.GENERAL_FITNESS -> if (cardioItems < AutoFitConstants.CARDIO_GENERAL_ITEMS_PER_WEEK) {
            reminders += Reminder(
                ReminderKind.CARDIO_AMOUNT,
                "General fitness works best with ${AutoFitConstants.CARDIO_GENERAL_ITEMS_PER_WEEK} cardio sessions a week (about ${AutoFitConstants.CARDIO_GENERAL_MINUTES} minutes each)."
            )
        }
        TrainingGoal.HYPERTROPHY -> if (cardioItems < AutoFitConstants.CARDIO_HYPERTROPHY_ITEMS_PER_WEEK) {
            reminders += Reminder(
                ReminderKind.CARDIO_AMOUNT,
                "Add ${AutoFitConstants.CARDIO_HYPERTROPHY_ITEMS_PER_WEEK} short, easy cardio session a week (${AutoFitConstants.CARDIO_EASY_MINUTES_LOW}-${AutoFitConstants.CARDIO_EASY_MINUTES_HIGH} minutes, after lifting)."
            )
        }
        TrainingGoal.STRENGTH -> if (cardioItems > AutoFitConstants.CARDIO_STRENGTH_MAX_ITEMS_PER_WEEK) {
            reminders += Reminder(
                ReminderKind.CARDIO_AMOUNT,
                "For a strength goal, ${AutoFitConstants.CARDIO_STRENGTH_MAX_ITEMS_PER_WEEK} short, easy cardio session a week is enough."
            )
        }
    }
    return reminders
}
