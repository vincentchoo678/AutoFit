package com.autofit.domain.routine

import com.autofit.domain.common.AutoFitConstants as C
import com.autofit.domain.model.CardioEffort
import com.autofit.domain.model.DailyActivity
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.ProgressionTier
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import com.autofit.domain.model.TrackingType
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutineRemindersTest {

    private fun master(name: String, group: String, compound: Boolean) = MasterExercise(name.hashCode().toLong(), name, group, "Barbell", compound, emptySet())

    private val library = listOf(
        master("Bench", "Chest", true), master("Row", "Back", true), master("Squat", "Legs", true), master("OHP", "Shoulders", true),
        master("Curl", "Arms", false), master("Plank", "Core", false), master("Fly", "Chest", false), master("Pulldown", "Back", true),
        master("Lunge", "Legs", true), master("Lateral", "Shoulders", false), master("Triceps", "Arms", false), master("Crunch", "Core", false),
        MasterExercise(99, "Bike", "Cardio", "Cardio", false, emptySet(), trackingType = TrackingType.CARDIO)
    ).associateBy { it.name }

    private fun s(name: String, sets: Int) = RoutineExercise(name, sets, 8, 12, 2f)
    private val bike = RoutineExercise("Bike", 1, 0, 0, 0f, kind = TrackingType.CARDIO, minutes = 20, effort = CardioEffort.MODERATE)

    private fun dayA(bench: Int = 3, row: Int = 6, includeBike: Boolean = true, includeCore: Boolean = true) = RoutineDay(
        "A",
        listOfNotNull(
            s("Bench", bench), s("Row", row), s("Squat", 3), s("OHP", 3), s("Curl", 3),
            if (includeCore) s("Plank", 2) else null, if (includeBike) bike else null
        )
    )

    private fun dayB(fly: Int = 3) = RoutineDay(
        "B", listOf(s("Pulldown", 6), s("Lunge", 3), s("Fly", fly), s("Lateral", 2), s("Triceps", 3), s("Crunch", 2), bike)
    )

    private val profile = UserProfile(
        ExperienceLevel.CONSISTENT, TrainingGoal.GENERAL_FITNESS, 2, TrainingLocation.GYM, emptySet(), dailyActivity = DailyActivity.SEDENTARY
    )

    private fun reminders(routine: GeneratedRoutine, p: UserProfile = profile) = routineReminders(routine, p, library)
    private fun kinds(routine: GeneratedRoutine, p: UserProfile = profile) = reminders(routine, p).map { it.kind }.toSet()

    private val good = GeneratedRoutine("Plan", listOf(dayA(), dayB()))

    @Test fun noReminders_whenEveryTargetIsMet() = assertEquals(emptyList<Reminder>(), reminders(good))

    // ---- one test per soft rule ----

    @Test fun lowWeeklyVolume_triggers() {
        val noCore = GeneratedRoutine("Plan", listOf(dayA(includeCore = false), dayB().copy(exercises = dayB().exercises.filter { it.exerciseName != "Crunch" })))
        val low = reminders(noCore).single { it.kind == ReminderKind.LOW_VOLUME }
        assertTrue(low.message, low.message.contains("Core (0"))
    }

    @Test fun volumeJustAtHalfOfTheLowerBound_isNotAReminder() {
        // General intermediate lower bound 8: half is 4. Core has exactly 4 in the baseline.
        assertEquals(4, weeklySetsByGroup(good, library).getValue("Core"))
        assertTrue(ReminderKind.LOW_VOLUME !in kinds(good))
    }

    @Test fun highWeeklyVolume_triggers_atMoreThanOneAndAHalfTimesTheUpperBound() {
        // General intermediate upper bound 12: 18 is fine, 19 is over.
        assertTrue(ReminderKind.HIGH_VOLUME !in kinds(GeneratedRoutine("Plan", listOf(dayA(bench = 3), dayB(fly = 15)))))   // chest 18
        assertTrue(ReminderKind.HIGH_VOLUME in kinds(GeneratedRoutine("Plan", listOf(dayA(bench = 3), dayB(fly = 16)))))    // chest 19
    }

    @Test fun physicalDailyActivity_lowersTheUpperBoundBy20Percent() {
        val chest16 = GeneratedRoutine("Plan", listOf(dayA(bench = 3), dayB(fly = 13))) // 16 chest sets
        assertTrue(ReminderKind.HIGH_VOLUME !in kinds(chest16)) // sedentary: 16 <= 18
        assertTrue(ReminderKind.HIGH_VOLUME in kinds(chest16, profile.copy(dailyActivity = DailyActivity.PHYSICAL))) // 12 x 0.8 -> 10, x 1.5 = 15
    }

    @Test fun tooManySetsInADay_triggers() {
        val long = GeneratedRoutine("Plan", listOf(dayA(bench = 6), dayB())) // A has 23 sets, limit 20
        assertTrue(ReminderKind.SETS_PER_DAY in kinds(long))
        assertTrue(ReminderKind.SETS_PER_DAY !in kinds(good))
    }

    @Test fun beginnerLimitIsSixteenSetsPerDay() {
        val beginner = profile.copy(experienceLevel = ExperienceLevel.SOME)
        assertTrue(ReminderKind.SETS_PER_DAY in kinds(good, beginner)) // 20 and 19 sets
    }

    @Test fun exercisesPerDay_followTheExperienceLevel() {
        val short = GeneratedRoutine("Plan", listOf(dayA().copy(exercises = dayA().exercises.take(4)), dayB()))
        assertTrue(ReminderKind.EXERCISES_PER_DAY in kinds(short)) // intermediate wants 5-7
        assertTrue(ReminderKind.EXERCISES_PER_DAY in kinds(good, profile.copy(experienceLevel = ExperienceLevel.NEW))) // NEW wants 3-5, has 7
        assertTrue(ReminderKind.EXERCISES_PER_DAY !in kinds(good))
    }

    @Test fun isolationBeforeCompound_triggers() {
        val bad = dayA().copy(exercises = listOf(s("Curl", 3), s("Bench", 3)) + dayA().exercises.drop(2))
        assertTrue(ReminderKind.COMPOUND_ORDER in kinds(GeneratedRoutine("Plan", listOf(bad, dayB()))))
        assertTrue(ReminderKind.COMPOUND_ORDER !in kinds(good))
    }

    @Test fun pullingLessThanPushing_triggers() {
        val weakBack = GeneratedRoutine("Plan", listOf(dayA(row = 1), dayB().copy(exercises = dayB().exercises.filter { it.exerciseName != "Pulldown" })))
        assertTrue(ReminderKind.PULL_VS_PUSH in kinds(weakBack))
        assertTrue(ReminderKind.PULL_VS_PUSH !in kinds(good))
    }

    @Test fun cardioAmount_followsTheGoal() {
        val noCardio = GeneratedRoutine("Plan", listOf(dayA(includeBike = false), dayB().copy(exercises = dayB().exercises.dropLast(1))))
        assertTrue(ReminderKind.CARDIO_AMOUNT in kinds(noCardio)) // general fitness: 2 a week
        assertTrue(ReminderKind.CARDIO_AMOUNT in kinds(noCardio, profile.copy(primaryGoal = TrainingGoal.HYPERTROPHY))) // 1 a week
        assertTrue(ReminderKind.CARDIO_AMOUNT !in kinds(noCardio, profile.copy(primaryGoal = TrainingGoal.STRENGTH))) // 0-1 is fine
        assertTrue(ReminderKind.CARDIO_AMOUNT in kinds(good, profile.copy(primaryGoal = TrainingGoal.STRENGTH))) // 2 is more than 1
    }

    // ---- ranges ----

    @Test fun weeklyVolumeRange_followsThePrinciplesTable() {
        assertEquals(VolumeRange(8, 12), weeklyVolumeRange(TrainingGoal.HYPERTROPHY, ProgressionTier.BEGINNER, "Chest", false))
        assertEquals(VolumeRange(10, 16), weeklyVolumeRange(TrainingGoal.HYPERTROPHY, ProgressionTier.BEGINNER, "Legs", false))
        assertEquals(VolumeRange(6, 12), weeklyVolumeRange(TrainingGoal.HYPERTROPHY, ProgressionTier.BEGINNER, "Arms", false))
        assertEquals(VolumeRange(14, 22), weeklyVolumeRange(TrainingGoal.HYPERTROPHY, ProgressionTier.INTERMEDIATE, "Legs", false))
        assertEquals(VolumeRange(8, 16), weeklyVolumeRange(TrainingGoal.HYPERTROPHY, ProgressionTier.INTERMEDIATE, "Arms", false))
        assertEquals(VolumeRange(6, 10), weeklyVolumeRange(TrainingGoal.STRENGTH, ProgressionTier.BEGINNER, "Back", false))
        assertEquals(VolumeRange(8, 14), weeklyVolumeRange(TrainingGoal.STRENGTH, ProgressionTier.INTERMEDIATE, "Back", false))
        assertEquals(VolumeRange(6, 10), weeklyVolumeRange(TrainingGoal.GENERAL_FITNESS, ProgressionTier.BEGINNER, "Core", false))
        assertEquals(VolumeRange(8, 12), weeklyVolumeRange(TrainingGoal.GENERAL_FITNESS, ProgressionTier.INTERMEDIATE, "Core", false))
    }

    @Test fun physical_keepsTheLowerBound_andReducesTheUpper() {
        val r = weeklyVolumeRange(TrainingGoal.HYPERTROPHY, ProgressionTier.INTERMEDIATE, "Chest", physical = true)
        assertEquals(12, r.low)
        assertEquals(15, r.high) // 18 x 0.8 = 14.4, rounded up
    }

    @Test fun unknownExercises_areSkipped_notCrashed() {
        val routine = GeneratedRoutine("Plan", listOf(RoutineDay("A", listOf(s("Mystery", 5)))))
        assertEquals(0, weeklySetsByGroup(routine, library).values.sum())
        reminders(routine) // must not throw
    }

    @Test fun constantsMatchTheThresholds() {
        assertEquals(0.5f, C.VOLUME_REMINDER_LOW_SHARE, 0f)
        assertEquals(1.5f, C.VOLUME_REMINDER_HIGH_MULTIPLE, 0f)
    }
}
