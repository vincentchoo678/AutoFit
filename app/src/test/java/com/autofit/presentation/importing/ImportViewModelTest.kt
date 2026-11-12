package com.autofit.presentation.importing

import com.autofit.domain.exercise.CustomExerciseManager
import com.autofit.domain.importing.ImportOptions
import com.autofit.domain.importing.WeightUnit
import com.autofit.domain.importing.seedLibrary
import com.autofit.domain.importing.strongResource
import com.autofit.testing.FakeImportRepository
import com.autofit.testing.FakeLibrary
import com.autofit.testing.FakeRoutines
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
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class ImportViewModelTest {

    @get:Rule val main = MainDispatcherRule()

    private class Rig {
        val repo = FakeImportRepository()
        val library = FakeLibrary(seedLibrary())
        var batches = 0
    }

    private fun vm(rig: Rig) = ImportViewModel(
        importRepository = rig.repo, library = rig.library, customExercises = CustomExerciseManager(rig.library, FakeRoutines()),
        zone = ZoneId.of("UTC"), compute = main.dispatcher, newBatchId = { "batch-${++rig.batches}" }
    )

    private val farmers = "farmer's walk, heavy (dumbbell) \uD83D\uDCAA"
    private val assisted = "pull up (assisted)"

    private fun ImportViewModel.loadSample() = onFileText(strongResource("strong_sample.csv"), "strong_workouts.csv")

    private fun ImportViewModel.decideAll() {
        onDecision(farmers, ExerciseDecision.Skip)
    }

    private val ImportViewModel.s get() = state.value

    // ------------------------------------------------------------------ preview

    @Test fun preview_countsWorkoutsSetsSkipsAndExercises_andSavesNothing() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = vm(rig)
        vm.loadSample()
        val p = vm.s.preview!!
        assertEquals(ImportStage.PREVIEW, vm.s.stage)
        assertEquals(5, p.workouts)
        assertEquals(11, p.sets)
        assertEquals(1, p.warmupsSkipped)
        assertEquals(1, p.dropsSkipped)
        assertEquals(3, p.cardioRows) // plank (timed), running, walking
        assertEquals(2, p.invalidRows)
        assertEquals(0, p.duplicates)
        assertEquals(8, p.exercisesMatched)
        assertEquals(2, p.exercisesToReview)
        assertTrue(rig.repo.stored.isEmpty()) // nothing saved yet
    }

    @Test fun review_listsOnlyTheUnmatchedNames_andApplyWaitsForEveryDecision() = runTest(main.dispatcher) {
        val vm = vm(Rig())
        vm.loadSample()
        assertEquals(setOf(farmers, assisted), vm.s.review.map { it.key }.toSet())
        // The assisted name starts as "Create as custom": it is never merged into the normal exercise.
        assertTrue(vm.s.decisions[assisted] is ExerciseDecision.CreateCustom)
        assertNull(vm.s.decisions[farmers])
        assertFalse(vm.s.canApply)
        vm.onDecision(farmers, ExerciseDecision.Skip)
        assertTrue(vm.s.canApply)
        vm.onClearDecision(farmers)
        assertFalse(vm.s.canApply)
    }

    // ------------------------------------------------------------------ bulk decisions

    @Test fun createAllCustom_fillsOnlyUndecidedRows_usingTheInferredDraft_andEnablesApply() = runTest(main.dispatcher) {
        val vm = vm(Rig())
        vm.loadSample()
        assertEquals(1, vm.s.undecidedCount) // the assisted name already starts as custom
        vm.onCreateAllCustom()
        val f = vm.s.review.first { it.key == farmers }
        assertEquals(ExerciseDecision.CreateCustom(f.inferred), vm.s.decisions[farmers])
        assertEquals(0, vm.s.undecidedCount)
        assertTrue(vm.s.canApply)
    }

    @Test fun createAllCustom_keepsAnExplicitMatch() = runTest(main.dispatcher) {
        val vm = vm(Rig())
        vm.loadSample()
        val match = ExerciseDecision.MatchTo(1L, "Some exercise")
        vm.onDecision(farmers, match)
        vm.onCreateAllCustom()
        assertEquals(match, vm.s.decisions[farmers])
    }

    @Test fun skipAll_skipsOnlyUndecidedRows() = runTest(main.dispatcher) {
        val vm = vm(Rig())
        vm.loadSample()
        vm.onSkipAll()
        assertTrue(vm.s.decisions[farmers] is ExerciseDecision.Skip)
        assertTrue(vm.s.decisions[assisted] is ExerciseDecision.CreateCustom) // decided before: kept
        assertTrue(vm.s.canApply)
    }

    @Test fun aSecondBulkPress_changesNothing() = runTest(main.dispatcher) {
        val vm = vm(Rig())
        vm.loadSample()
        vm.onCreateAllCustom()
        val after = vm.s.decisions
        vm.onSkipAll()
        vm.onCreateAllCustom()
        assertEquals(after, vm.s.decisions)
    }

    @Test fun anInferredDraft_forAnUnmatchedName() = runTest(main.dispatcher) {
        val vm = vm(Rig())
        vm.loadSample()
        val a = vm.s.review.first { it.key == assisted }
        assertEquals("Back", a.inferred.muscleGroup)
        assertTrue(a.assisted)
        val f = vm.s.review.first { it.key == farmers }
        assertEquals(setOf(com.autofit.domain.model.Equipment.DUMBBELLS), f.inferred.equipment)
    }

    @Test fun aFileThatIsNotFromStrong_showsAMessage_andStaysOnTheFirstStep() = runTest(main.dispatcher) {
        val vm = vm(Rig())
        vm.onFileText(strongResource("not_strong.csv"), "x.csv")
        assertEquals(ImportStage.PICK, vm.s.stage)
        assertNotNull(vm.s.errorMessage)
        assertNull(vm.s.preview)
    }

    @Test fun changingTheUnitOrDropOption_recomputesThePreview_keepingDecisions() = runTest(main.dispatcher) {
        val vm = vm(Rig())
        vm.loadSample()
        vm.onDecision(farmers, ExerciseDecision.Skip)
        vm.onIncludeDrops(true)
        assertEquals(0, vm.s.preview!!.dropsSkipped)
        assertEquals(12, vm.s.preview!!.sets)
        assertTrue(vm.s.decisions[farmers] is ExerciseDecision.Skip)
        vm.onUnit(WeightUnit.LB)
        assertEquals(WeightUnit.LB, vm.s.options.unit)
        vm.onUseFileNames(false)
        assertFalse(vm.s.options.useFileNames)
    }

    // ------------------------------------------------------------------ import

    @Test fun apply_createsCustomExercisesFirst_thenImportsEveryWorkout() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = vm(rig)
        vm.loadSample()
        vm.onDecision(farmers, ExerciseDecision.CreateCustom(vm.s.review.first { it.key == farmers }.inferred))
        vm.onApply()

        val r = vm.s.result!!
        assertEquals(ImportStage.DONE, vm.s.stage)
        assertEquals(5, r.importedWorkouts)
        assertEquals(11, r.sets)
        assertEquals(2, r.cardioLogs)
        assertEquals(1, r.timedSkipped) // the timed plank
        assertEquals(5, rig.repo.stored.size)
        assertEquals(1, rig.repo.insertBatchCalls) // 5 workouts fit one batch

        val custom = rig.library.inserted.map { it.name }
        assertEquals(2, custom.size)
        assertTrue(rig.library.inserted.all { it.isCustom })
        // The workouts reference the created ids.
        val farmersId = rig.library.all.first { it.name.startsWith("Farmer") }.id
        assertTrue(rig.repo.stored.flatMap { it.workout.sets }.any { it.exerciseId == farmersId })
    }

    @Test fun apply_storesRirFromRpe_noneWhenEmpty_andRenumbersSets() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = vm(rig)
        vm.loadSample()
        vm.onDecision(farmers, ExerciseDecision.Skip)
        vm.onApply()
        val benchId = rig.library.all.first { it.name == "Barbell Bench Press" }.id
        val bench = rig.repo.stored[0].workout.sets.filter { it.exerciseId == benchId }
        assertEquals(listOf(1, 2, 3), bench.map { it.setNumber })
        assertEquals(listOf<Float?>(2f, 0f, 0f), bench.map { it.rir })
        val squatId = rig.library.all.first { it.name == "Barbell Squat" }.id
        assertEquals(listOf<Float?>(null, 1f), rig.repo.stored[1].workout.sets.filter { it.exerciseId == squatId }.map { it.rir })
    }

    @Test fun apply_importsAsCompletedWorkouts_withNoRoutine() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = vm(rig)
        vm.loadSample()
        vm.onDecision(farmers, ExerciseDecision.Skip)
        vm.onApply()
        val w = rig.repo.stored[0].workout
        assertEquals("Push Day, Heavy", w.name)
        assertEquals(7080_000L, w.endMillis - w.startMillis)
    }

    @Test fun apply_matchToAnExistingExercise() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = vm(rig)
        vm.loadSample()
        val press = rig.library.all.first { it.name == "Dumbbell Fly" }
        vm.onDecision(farmers, ExerciseDecision.MatchTo(press.id, press.name))
        vm.onApply()
        assertTrue(rig.repo.stored.flatMap { it.workout.sets }.any { it.exerciseId == press.id })
        assertEquals(1, rig.library.inserted.size) // only the assisted one was created
    }

    @Test fun skippedName_isLeftOut() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = vm(rig)
        vm.loadSample()
        vm.onDecision(farmers, ExerciseDecision.Skip)
        vm.onApply()
        assertEquals(1, vm.s.result!!.skippedByChoice)
    }

    @Test fun importing_theSameFileTwice_addsNothing() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = vm(rig)
        vm.loadSample()
        vm.onDecision(farmers, ExerciseDecision.Skip)
        vm.onApply()
        val createdBefore = rig.library.inserted.size
        val storedBefore = rig.repo.stored.size

        vm.onStartOver()
        vm.loadSample()
        assertEquals(5, vm.s.preview!!.duplicates)
        vm.onDecision(farmers, ExerciseDecision.CreateCustom(vm.s.review.first { it.key == farmers }.inferred))
        vm.onApply()

        assertEquals(0, vm.s.result!!.importedWorkouts)
        assertEquals(5, vm.s.result!!.duplicates)
        assertEquals("0 new workouts (5 duplicates)", resultTitle(vm.s.result!!))
        assertEquals(storedBefore, rig.repo.stored.size)
        assertEquals(createdBefore, rig.library.inserted.size) // nothing created for a pure re-import
    }

    @Test fun aWorkoutAlreadyRecordedInAutoFit_isNotDuplicatedByTheImport() = runTest(main.dispatcher) {
        val rig = Rig()
        rig.repo.existing = setOf(java.time.LocalDateTime.of(2026, 1, 7, 7, 0, 0).atZone(ZoneId.of("UTC")).toEpochSecond())
        val vm = vm(rig)
        vm.loadSample()
        assertEquals(1, vm.s.preview!!.duplicates)
        vm.onDecision(farmers, ExerciseDecision.Skip)
        vm.onApply()
        assertEquals(4, vm.s.result!!.importedWorkouts)
    }

    @Test fun manyWorkouts_areInsertedInBatchesOfFifty() = runTest(main.dispatcher) {
        val rig = Rig()
        val rows = (1..120).joinToString("\n") { i ->
            "2025-%02d-%02d 08:00:00,W,30m,Squat (Barbell),1,100.0,5.0,0,0.0,".format((i - 1) / 28 + 1, (i - 1) % 28 + 1)
        }
        val vm = vm(rig)
        vm.onFileText("Date,Workout Name,Duration,Exercise Name,Set Order,Weight,Reps,Distance,Seconds,RPE\n$rows\n", "big.csv")
        vm.onApply()
        assertEquals(120, vm.s.result!!.importedWorkouts)
        assertEquals(3, rig.repo.insertBatchCalls) // 50 + 50 + 20
    }

    // ------------------------------------------------------------------ remove

    @Test fun removeBatch_deletesOnlyThatBatch_andItsUnusedCustomExercises() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = vm(rig)
        vm.loadSample()
        vm.onDecision(farmers, ExerciseDecision.CreateCustom(vm.s.review.first { it.key == farmers }.inferred))
        vm.onApply() // batch-1: 5 workouts, 2 custom exercises
        vm.onStartOver()
        vm.onFileText(strongResource("strong_second.csv"), "second.csv")
        vm.onApply() // batch-2: 2 workouts
        assertEquals(7, rig.repo.stored.size)
        assertEquals(2, vm.s.batches.size)

        val first = vm.s.batches.first { it.workoutCount == 5 }
        vm.onRemoveRequested(first)
        assertEquals(first, vm.s.confirmRemove)
        vm.onRemoveConfirmed()

        assertEquals(2, rig.repo.stored.size)
        assertTrue(rig.repo.stored.all { it.batchId == "batch-2" })
        assertEquals(2, rig.library.deleted.size) // both custom exercises were unused
        assertEquals(1, vm.s.batches.size)
        assertEquals("Removed 5 imported workouts.", vm.s.removedMessage)
    }

    @Test fun removeBatch_keepsACustomExerciseThatIsStillUsed() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = vm(rig)
        vm.loadSample()
        vm.onDecision(farmers, ExerciseDecision.CreateCustom(vm.s.review.first { it.key == farmers }.inferred))
        vm.onApply()
        val farmersId = rig.library.all.first { it.name.startsWith("Farmer") }.id
        rig.library.loggedSets = mapOf(farmersId to 3) // used by an AutoFit workout meanwhile

        vm.onRemoveRequested(vm.s.batches.single())
        vm.onRemoveConfirmed()
        assertFalse(farmersId in rig.library.deleted)
        assertEquals(1, rig.library.deleted.size) // only the unused one went
    }

    @Test fun cancellingTheRemoveDialog_changesNothing() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = vm(rig)
        vm.loadSample()
        vm.onDecision(farmers, ExerciseDecision.Skip)
        vm.onApply()
        vm.onRemoveRequested(vm.s.batches.single())
        vm.onRemoveDismissed()
        assertNull(vm.s.confirmRemove)
        assertEquals(5, rig.repo.stored.size)
    }

    @Test fun noAiAnywhere_theViewModelTakesNoAiDependency() {
        val params = ImportViewModel::class.java.declaredConstructors.flatMap { it.parameterTypes.toList() }.map { it.name }
        assertTrue(params.none { it.contains("Ai") && it.contains("Client") })
    }
}
