package com.autofit.presentation.workout

import com.autofit.domain.exercise.CustomExerciseManager
import com.autofit.domain.history.CompletedExercise
import com.autofit.domain.history.CompletedWorkout
import com.autofit.domain.history.LoggedSet
import com.autofit.domain.model.CardioEffort
import com.autofit.domain.model.CardioResult
import com.autofit.domain.model.EffortTap
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.RirSource
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.TrackingType
import com.autofit.domain.model.UserProfile
import com.autofit.domain.workout.EditedExercise
import com.autofit.domain.workout.LoggedSetRecord
import com.autofit.domain.workout.SetField
import com.autofit.domain.workout.WorkoutTimes
import com.autofit.testing.FakeHistory
import com.autofit.testing.FakeLibrary
import com.autofit.testing.FakeProfile
import com.autofit.testing.FakeRoutines
import com.autofit.testing.FakeSettings
import com.autofit.testing.FakeWorkoutRepo
import com.autofit.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class EditWorkoutViewModelTest {

    @get:Rule val main = MainDispatcherRule()

    private val bench = MasterExercise(1, "Barbell Bench Press", "Chest", "Barbell", true, setOf(Equipment.BARBELL, Equipment.BENCH))
    private val fly = MasterExercise(2, "Cable Fly", "Chest", "Cable", false, setOf(Equipment.CABLE_STATION))
    private val incline = MasterExercise(3, "Incline Dumbbell Press", "Chest", "Dumbbell", true, setOf(Equipment.DUMBBELLS, Equipment.BENCH))
    private val bike = MasterExercise(4, "Stationary Bike", "Cardio", "Cardio", false, emptySet(), trackingType = TrackingType.CARDIO)

    private val started = 1_700_000_000_000L
    private val finished = started + 3_600_000L

    private class Rig(val workouts: FakeWorkoutRepo = FakeWorkoutRepo(), val settings: FakeSettings = FakeSettings())

    private fun set(ex: Long, n: Int, kg: Float, reps: Int, t: Long, rir: Float? = 2f, source: RirSource? = RirSource.LOGGED, target: Float? = 2f) =
        LoggedSetRecord(ex, n, kg, reps, rir, target, t, rirSource = source)

    /** Bench x2 sets then Fly x1, logged in that order. */
    private fun standardLog() = mutableListOf(
        set(1, 1, 80f, 8, 1_000), set(1, 2, 80f, 7, 2_000), set(2, 1, 20f, 12, 3_000)
    )

    private fun viewModel(
        rig: Rig, level: ExperienceLevel = ExperienceLevel.CONSISTENT, masters: List<MasterExercise> = listOf(bench, fly, incline, bike)
    ): EditWorkoutViewModel {
        val workout = CompletedWorkout(
            id = 5, dayName = "Push A", startedAt = Instant.ofEpochMilli(started), finishedAt = Instant.ofEpochMilli(finished),
            durationMinutes = 60, exercises = listOf(CompletedExercise(1, "Barbell Bench Press", false, listOf(LoggedSet(1, 80f, 8, 2f)))),
            routineId = 9
        )
        val library = FakeLibrary(masters)
        val profile = UserProfile(level, TrainingGoal.STRENGTH, 3, TrainingLocation.GYM, emptySet())
        return EditWorkoutViewModel(
            workoutId = 5, workoutRepository = rig.workouts, historyRepository = FakeHistory(listOf(workout)),
            masterExerciseRepository = library, profileRepository = FakeProfile(profile), settingsRepository = rig.settings,
            customExercises = CustomExerciseManager(library, FakeRoutines()), zone = java.time.ZoneId.of("UTC")
        )
    }

    private val EditWorkoutViewModel.s get() = uiState.value
    private fun Rig.saved(): List<EditedExercise> = workouts.replaceCalls.single().second

    // ------------------------------------------------------------------ build from logged sets

    @Test fun editState_isBuiltFromTheLoggedSets_allTicked_inFirstLoggedOrder() = runTest(main.dispatcher) {
        val rig = Rig(FakeWorkoutRepo().apply { logged = mutableListOf(set(2, 1, 20f, 12, 3_000), set(1, 2, 80f, 7, 2_000), set(1, 1, 80f, 8, 1_000)) })
        val vm = viewModel(rig)
        assertTrue(vm.s.editMode)
        assertEquals(listOf("Barbell Bench Press", "Cable Fly"), vm.s.exercises.map { it.exercise.name }) // bench was logged first
        val benchRows = vm.s.exercises[0].rows
        assertEquals(listOf(1, 2), benchRows.map { it.setNumber })
        assertEquals(listOf("80", "80"), benchRows.map { it.kgText })
        assertEquals(listOf("8", "7"), benchRows.map { it.repsText })
        assertTrue(vm.s.exercises.all { ex -> ex.rows.all { it.isDone } })
        assertTrue(vm.s.saveEnabled)
        assertEquals("Push A, ${"%d Nov 2023".format(14)}", vm.s.editSubtitle)
        assertFalse(vm.s.editHasChanges)
    }

    @Test fun editMode_hasNoLiveSession_noRest_noWarmups_noPrescription_noReadiness() = runTest(main.dispatcher) {
        val rig = Rig(FakeWorkoutRepo().apply { logged = standardLog() })
        val vm = viewModel(rig)
        assertNull(vm.s.restTimer)
        assertTrue(vm.s.exercises.all { it.warmups.isEmpty() && it.prescription == null })
        assertEquals(0, rig.workouts.startedWorkouts) // no live workout is started
    }

    @Test fun previous_isTheSessionBeforeThisWorkout() = runTest(main.dispatcher) {
        val rig = Rig(FakeWorkoutRepo().apply {
            logged = standardLog()
            previousBefore[1] = listOf(PreviousSet(1, 75f, 8, 2f), PreviousSet(2, 75f, 8, 2f))
            // A NEWER workout must not show up: only the "before" query is used.
            previousSets[1] = listOf(PreviousSet(1, 999f, 1, 0f))
        })
        val vm = viewModel(rig)
        assertEquals(75f, vm.s.exercises[0].rows[0].previous!!.weightKg, 0f)
        assertEquals(75f, vm.s.exercises[0].rows[1].previous!!.weightKg, 0f)
        assertTrue(rig.workouts.previousBeforeCalls.all { it.second == 5L && it.third == started }) // excludes itself, bounded by its start
        assertNull(vm.s.exercises[1].rows[0].previous)
    }

    // ------------------------------------------------------------------ editing and saving

    @Test fun save_replacesTheWorkoutOnce_withTheEditedSets_andNothingElseIsWritten() = runTest(main.dispatcher) {
        val rig = Rig(FakeWorkoutRepo().apply { logged = standardLog() })
        val vm = viewModel(rig)
        vm.onSetFieldChanged(0, 1, SetField.WEIGHT, "82.5") // fix a typo while the row stays ticked
        vm.onSave()
        vm.onSave() // a second tap must not save twice
        assertEquals(1, rig.workouts.replaceCalls.size)
        val (id, exercises, times) = rig.workouts.replaceCalls.single()
        assertEquals(5L, id)
        assertNull(times) // times unchanged unless edited
        assertEquals(82.5f, exercises[0].sets[0].weightKg, 0f)
        assertEquals(80f, exercises[0].sets[1].weightKg, 0f)
        assertEquals(listOf(1L, 2L), exercises.map { it.exerciseId })
        assertTrue(vm.s.editSaved)
        // A live-session write never happens in edit mode.
        assertTrue(rig.workouts.logSetCalls.isEmpty() && rig.workouts.unlogCalls.isEmpty() && rig.workouts.completed.isEmpty())
        assertTrue(rig.workouts.completedBetween.isEmpty() && rig.workouts.discarded.isEmpty())
    }

    @Test fun untick_removesTheSetOnSave() = runTest(main.dispatcher) {
        val rig = Rig(FakeWorkoutRepo().apply { logged = standardLog() })
        val vm = viewModel(rig)
        vm.onToggleSet(0, 1)
        vm.onSave()
        assertEquals(listOf(7), rig.saved()[0].sets.map { it.reps }) // only the second set is left
    }

    @Test fun addSet_isUnticked_untilTicked_thenSaved() = runTest(main.dispatcher) {
        val rig = Rig(FakeWorkoutRepo().apply { logged = standardLog() })
        val vm = viewModel(rig)
        vm.onAddSet(0)
        val added = vm.s.exercises[0].rows.last()
        assertEquals(3, added.setNumber)
        assertFalse(added.isDone)
        vm.onSave()
        assertEquals(2, rig.saved()[0].sets.size) // the untouched new row is not a logged set
        vm.onSavedHandled()
    }

    @Test fun addSet_thenTick_isSaved() = runTest(main.dispatcher) {
        val rig = Rig(FakeWorkoutRepo().apply { logged = standardLog() })
        val vm = viewModel(rig)
        vm.onAddSet(0)
        vm.onSetFieldChanged(0, 3, SetField.WEIGHT, "85")
        vm.onSetFieldChanged(0, 3, SetField.REPS, "5")
        vm.onToggleSet(0, 3)
        vm.onSave()
        assertEquals(listOf(8, 7, 5), rig.saved()[0].sets.map { it.reps })
        assertEquals(85f, rig.saved()[0].sets[2].weightKg, 0f)
    }

    @Test fun swipeDeleteSet_renumbers_andDeleteExerciseWithUndo() = runTest(main.dispatcher) {
        val rig = Rig(FakeWorkoutRepo().apply { logged = standardLog() })
        val vm = viewModel(rig)
        vm.onDeleteSet(0, 1)
        assertEquals(listOf(1), vm.s.exercises[0].rows.map { it.setNumber })
        vm.onRemoveExercise(1)
        assertEquals(listOf("Barbell Bench Press"), vm.s.exercises.map { it.exercise.name })
        vm.onUndoRemove()
        assertEquals(listOf("Barbell Bench Press", "Cable Fly"), vm.s.exercises.map { it.exercise.name }) // back in place
        vm.onRemoveExercise(1)
        vm.onSave()
        assertEquals(listOf(1L), rig.saved().map { it.exerciseId }) // the removed exercise is not saved
    }

    @Test fun validation_aWorkoutNeedsAtLeastOneTickedSet() = runTest(main.dispatcher) {
        val rig = Rig(FakeWorkoutRepo().apply { logged = mutableListOf(set(1, 1, 80f, 8, 1_000)) })
        val vm = viewModel(rig)
        assertTrue(vm.s.saveEnabled)
        vm.onToggleSet(0, 1)
        assertFalse(vm.s.saveEnabled)
        vm.onSave()
        assertTrue(rig.workouts.replaceCalls.isEmpty())
        vm.onToggleSet(0, 1) // tick it again
        assertTrue(vm.s.saveEnabled)
    }

    @Test fun anInvalidRow_isMarked_andNotSaved() = runTest(main.dispatcher) {
        val rig = Rig(FakeWorkoutRepo().apply { logged = standardLog() })
        val vm = viewModel(rig)
        vm.onSetFieldChanged(0, 2, SetField.REPS, "")
        vm.onSave()
        assertTrue(rig.workouts.replaceCalls.isEmpty())
        assertEquals(SetField.REPS, vm.s.exercises[0].rows[1].errorField)
        assertNotNull(vm.s.errorMessage)
    }

    @Test fun reorder_changesTheSavedOrder() = runTest(main.dispatcher) {
        val rig = Rig(FakeWorkoutRepo().apply { logged = standardLog() })
        val vm = viewModel(rig)
        vm.onMoveExercise(0, 1)
        vm.onSave()
        assertEquals(listOf(2L, 1L), rig.saved().map { it.exerciseId })
    }

    // ------------------------------------------------------------------ times, cancel

    @Test fun times_areSavedOnlyWhenEdited() = runTest(main.dispatcher) {
        val rig = Rig(FakeWorkoutRepo().apply { logged = standardLog() })
        val vm = viewModel(rig)
        val edited = WorkoutTimes(started - 3_600_000L, finished - 3_600_000L)
        vm.onTimesChanged(edited)
        assertTrue(vm.s.editHasChanges)
        assertEquals(edited.startMillis, vm.s.editStartMillis)
        vm.onSave()
        assertEquals(edited, rig.workouts.replaceCalls.single().third)
    }

    @Test fun sameTimesAgain_isNotAChange() = runTest(main.dispatcher) {
        val rig = Rig(FakeWorkoutRepo().apply { logged = standardLog() })
        val vm = viewModel(rig)
        vm.onTimesChanged(WorkoutTimes(started, finished))
        assertFalse(vm.s.editHasChanges)
        vm.onSave()
        assertNull(rig.workouts.replaceCalls.single().third)
    }

    @Test fun cancel_withNoChanges_savesNothing_andChangesAreDetected() = runTest(main.dispatcher) {
        val rig = Rig(FakeWorkoutRepo().apply { logged = standardLog() })
        val vm = viewModel(rig)
        assertFalse(vm.s.editHasChanges) // back would leave at once
        vm.onSetFieldChanged(0, 1, SetField.REPS, "9")
        assertTrue(vm.s.editHasChanges) // back would ask "Discard changes?"
        vm.onSetFieldChanged(0, 1, SetField.REPS, "8")
        assertFalse(vm.s.editHasChanges) // typed back to the original
        assertTrue(rig.workouts.replaceCalls.isEmpty())
    }

    // ------------------------------------------------------------------ RIR, import fields, beginner layout

    @Test fun anImportedSet_keepsItsRirAndSource_andItsMissingTarget() = runTest(main.dispatcher) {
        val rig = Rig(FakeWorkoutRepo().apply {
            logged = mutableListOf(set(1, 1, 60f, 8, 1_000, rir = 2f, source = RirSource.IMPORTED_RPE, target = null), set(1, 2, 60f, 8, 2_000, rir = null, source = null, target = null))
        })
        val vm = viewModel(rig)
        vm.onSetFieldChanged(0, 2, SetField.WEIGHT, "62.5")
        vm.onSave()
        val sets = rig.saved()[0].sets
        assertEquals(2f, sets[0].rirAchieved)
        assertEquals(RirSource.IMPORTED_RPE, sets[0].rirSource)
        assertNull(sets[0].targetRir)
        assertNull(sets[1].rirAchieved) // a blank RIR stays blank in edit mode
        assertNull(sets[1].rirSource)
    }

    @Test fun routineTarget_isKept() = runTest(main.dispatcher) {
        val rig = Rig(FakeWorkoutRepo().apply { logged = standardLog() })
        val vm = viewModel(rig)
        vm.onSave()
        assertTrue(rig.saved().flatMap { it.sets }.all { it.targetRir == 2f })
    }

    @Test fun beginner_effortTap_isEditable_andWritesTheEstimateWithItsSource() = runTest(main.dispatcher) {
        val rig = Rig(FakeWorkoutRepo().apply {
            logged = mutableListOf(
                set(1, 1, 40f, 10, 1_000, rir = 2f, source = RirSource.EFFORT_TAP), set(1, 2, 40f, 10, 2_000, rir = 2f, source = RirSource.EFFORT_TAP)
            )
        })
        val vm = viewModel(rig, level = ExperienceLevel.SOME)
        assertTrue(vm.s.simplified)
        assertEquals(EffortTap.GOOD, vm.s.exercises[0].effortTap)
        vm.onEffortTap(0, EffortTap.HARD)
        vm.onSave()
        assertTrue(rig.saved()[0].sets.all { it.rirAchieved == 0f && it.rirSource == RirSource.EFFORT_TAP })
    }

    @Test fun beginner_withNoTap_aNewSetGetsNoRir_andAnOldRirIsKept() = runTest(main.dispatcher) {
        val rig = Rig(FakeWorkoutRepo().apply { logged = mutableListOf(set(1, 1, 40f, 10, 1_000, rir = 1f, source = RirSource.LOGGED)) })
        val vm = viewModel(rig, level = ExperienceLevel.NEW)
        vm.onAddSet(0)
        vm.onToggleSet(0, 2)
        vm.onSave()
        val sets = rig.saved()[0].sets
        assertEquals(1f, sets[0].rirAchieved) // typed earlier: kept
        assertNull(sets[1].rirAchieved) // never typed in the beginner layout
    }

    @Test fun effortTap_isIgnoredOutsideTheBeginnerLayout() = runTest(main.dispatcher) {
        val rig = Rig(FakeWorkoutRepo().apply { logged = standardLog() })
        val vm = viewModel(rig)
        vm.onEffortTap(0, EffortTap.HARD)
        assertNull(vm.s.exercises[0].effortTap)
    }

    // ------------------------------------------------------------------ cardio

    @Test fun cardio_keepsItsExactStoredValues_untilEdited_andUntickRemovesIt() = runTest(main.dispatcher) {
        val stored = CardioResult(1_250, 4_200, CardioEffort.MODERATE)
        val rig = Rig(FakeWorkoutRepo().apply {
            logged = mutableListOf(LoggedSetRecord(4, 1, 0f, 0, null, null, 1_000, cardio = stored), set(1, 1, 80f, 8, 2_000))
        })
        val vm = viewModel(rig)
        vm.onSave()
        assertEquals(stored, rig.saved().first { it.exerciseId == 4L }.cardio) // 1250 s is not rounded to 21 min
        vm.onSavedHandled()
    }

    @Test fun cardio_editedMinutesAreSaved_andUntickedCardioIsDropped() = runTest(main.dispatcher) {
        val rig = Rig(FakeWorkoutRepo().apply {
            logged = mutableListOf(LoggedSetRecord(4, 1, 0f, 0, null, null, 1_000, cardio = CardioResult(1_200, null, CardioEffort.EASY)), set(1, 1, 80f, 8, 2_000))
        })
        val vm = viewModel(rig)
        vm.onCardioMinutesChanged(0, "30")
        vm.onSave()
        assertEquals(1_800, rig.saved().first { it.exerciseId == 4L }.cardio!!.durationSec)

        val rig2 = Rig(FakeWorkoutRepo().apply {
            logged = mutableListOf(LoggedSetRecord(4, 1, 0f, 0, null, null, 1_000, cardio = CardioResult(1_200)), set(1, 1, 80f, 8, 2_000))
        })
        val vm2 = viewModel(rig2)
        vm2.onToggleCardio(0)
        vm2.onSave()
        assertNull(rig2.saved().first { it.exerciseId == 4L }.cardio)
    }

    @Test fun aWorkoutWithOnlyACardioLog_canBeSaved() = runTest(main.dispatcher) {
        val rig = Rig(FakeWorkoutRepo().apply { logged = mutableListOf(LoggedSetRecord(4, 1, 0f, 0, null, null, 1_000, cardio = CardioResult(900))) })
        val vm = viewModel(rig)
        assertTrue(vm.s.saveEnabled)
        vm.onSave()
        assertEquals(1, rig.workouts.replaceCalls.size)
    }

    // ------------------------------------------------------------------ add exercise and swap (local only)

    @Test fun addExercises_appendsAnEmptyRow_andItIsSavedOnceTicked() = runTest(main.dispatcher) {
        val rig = Rig(FakeWorkoutRepo().apply { logged = standardLog(); previousBefore[3] = listOf(PreviousSet(1, 30f, 10, 2f)) })
        val vm = viewModel(rig)
        vm.addExercises(listOf(incline))
        val added = vm.s.exercises.last()
        assertEquals("Incline Dumbbell Press", added.exercise.name)
        assertEquals("30", added.rows[0].kgText) // "Previous" weight pre-fills, no prescription
        assertNull(added.prescription)
        vm.onSetFieldChanged(2, 1, SetField.REPS, "10")
        vm.onToggleSet(2, 1)
        vm.onSave()
        assertEquals(listOf(1L, 2L, 3L), rig.saved().map { it.exerciseId })
        assertNull(rig.saved()[2].sets[0].targetRir)
    }

    @Test fun swap_usesTheLocalCandidateList_andMovesTheLoggedSets() = runTest(main.dispatcher) {
        val rig = Rig(FakeWorkoutRepo().apply { logged = standardLog() })
        val vm = viewModel(rig)
        vm.onSwapRequested(0)
        val sheet = vm.s.swapSheet as SwapSheetState.CandidateList // never Loading / Suggestion: no AI, no cache
        assertTrue(sheet.candidates.any { it.id == incline.id })
        assertFalse(sheet.candidates.any { it.id == fly.id }) // already in the workout
        vm.onSwapSelect(incline)
        vm.onSwapConfirm()
        assertEquals("Incline Dumbbell Press", vm.s.exercises[0].exercise.name)
        assertEquals(SwapSheetState.Hidden, vm.s.swapSheet)
        vm.onSave()
        assertEquals(3L, rig.saved()[0].exerciseId)
        assertEquals(2, rig.saved()[0].sets.size) // the ticked sets moved with it
    }

    @Test fun swap_withNoCandidates_saysSo() = runTest(main.dispatcher) {
        val rig = Rig(FakeWorkoutRepo().apply { logged = mutableListOf(set(1, 1, 80f, 8, 1_000)) })
        val vm = viewModel(rig, masters = listOf(bench))
        vm.onSwapRequested(0)
        assertTrue(vm.s.swapSheet is SwapSheetState.NoCandidates)
    }

    @Test fun aMissingWorkout_showsAMessage_andSavesNothing() = runTest(main.dispatcher) {
        val rig = Rig()
        val library = FakeLibrary(listOf(bench))
        val vm = EditWorkoutViewModel(
            99, rig.workouts, FakeHistory(emptyList()), library, FakeProfile(null), rig.settings, CustomExerciseManager(library, FakeRoutines())
        )
        assertFalse(vm.s.isLoading)
        assertNotNull(vm.s.errorMessage)
        vm.onSave()
        assertTrue(rig.workouts.replaceCalls.isEmpty())
    }
}
