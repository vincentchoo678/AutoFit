package com.autofit.domain.overload

import com.autofit.domain.history.CompletedExercise
import com.autofit.domain.history.CompletedWorkout
import com.autofit.domain.history.LoggedSet
import com.autofit.domain.history.estimatedOneRepMax
import com.autofit.domain.history.weightForReps
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.TrackingType
import com.autofit.domain.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.temporal.ChronoUnit

class StartingWeightTest {

    private val now = Instant.parse("2026-11-18T12:00:00Z")

    private fun lift(
        id: Long, name: String, group: String = "Biceps", type: String = "Dumbbell", compound: Boolean = false,
        vararg equipment: Equipment = arrayOf(Equipment.DUMBBELLS), tracking: TrackingType = TrackingType.STRENGTH
    ) = MasterExercise(id, name, group, type, compound, equipment.toSet(), trackingType = tracking)

    private val curl = lift(1, "Dumbbell Curl")
    private val hammer = lift(2, "Hammer Curl")

    // ---- suggestStartingWeight ----

    @Test fun oneRelatedLift_e1rm50_range8_rir1_5_step1_25_gives30x8() {
        // 50 x 0.8 = 40; 40 / (1 + 9.5 / 30) = 30.38; rounded DOWN to the 1.25 step = 30.
        val s = suggestStartingWeight(hammer, listOf(RelatedLift("Dumbbell Curl", 50.0)), 8, 1.5f, 1.25f)!!
        assertEquals(30f, s.weightKg, 0f)
        assertEquals(8, s.reps)
        assertEquals("Dumbbell Curl", s.basedOn)
    }

    @Test fun twoRelatedLifts_theLowerOneIsUsed() {
        val s = suggestStartingWeight(
            hammer, listOf(RelatedLift("Strong Curl", 80.0), RelatedLift("Dumbbell Curl", 50.0)), 8, 1.5f, 1.25f
        )!!
        assertEquals("Dumbbell Curl", s.basedOn)
        assertEquals(30f, s.weightKg, 0f)
    }

    @Test fun noRelatedLift_isNull() {
        assertNull(suggestStartingWeight(hammer, emptyList(), 8, 1.5f, 1.25f))
    }

    @Test fun roundsDownToTheUsersStep_notNearest() {
        // raw 30.38 with a 2.5 step: 30 (not 32.5); a 5 step: 30; a 4 step: 28.
        val related = listOf(RelatedLift("Dumbbell Curl", 50.0))
        assertEquals(30f, suggestStartingWeight(hammer, related, 8, 1.5f, 2.5f)!!.weightKg, 0f)
        assertEquals(28f, suggestStartingWeight(hammer, related, 8, 1.5f, 4f)!!.weightKg, 0f)
    }

    @Test fun belowOneStep_isNull() {
        assertNull(suggestStartingWeight(hammer, listOf(RelatedLift("Light", 2.0)), 8, 1.5f, 1.25f))
    }

    @Test fun barbell_roundsDownToALoadableWeight_neverBelowTheBar() {
        val bench = lift(10, "Barbell Row", "Back", "Barbell", true, Equipment.BARBELL)
        val plates = listOf(20.0, 10.0, 5.0, 2.5, 1.25)
        // e1RM 100: 80 / 1.2833 (8 + 1.5 = 9.5 -> 1.3167) -> raw 60.8; loadable below that with a 20 kg bar: 60.
        val s = suggestStartingWeight(bench, listOf(RelatedLift("Lat Pulldown", 100.0)), 8, 1.5f, 1.25f, LoadableSettings(20.0, plates))!!
        assertEquals(60f, s.weightKg, 0f)
        // Below the bar: e1RM 20 gives a raw ~12 kg, under the 20 kg bar.
        assertNull(suggestStartingWeight(bench, listOf(RelatedLift("Light", 20.0)), 8, 1.5f, 1.25f, LoadableSettings(20.0, plates)))
    }

    @Test fun barbell_withOnlyBigPlates_snapsDownToWhatCanBeLoaded() {
        val bench = lift(10, "Barbell Row", "Back", "Barbell", true, Equipment.BARBELL)
        // Plates {20, 10, 5}, bar 20: loadable weights are 20, 30, 40, 50, 60, 70, ... raw 60.8 -> 60; raw 55 -> 50.
        val loadable = LoadableSettings(20.0, listOf(20.0, 10.0, 5.0))
        val related = listOf(RelatedLift("X", 90.4)) // 90.4 * 0.8 / 1.3167 = 54.9
        assertEquals(50f, suggestStartingWeight(bench, related, 8, 1.5f, 1.25f, loadable)!!.weightKg, 0f)
    }

    @Test fun neverForBodyweightOrCardio() {
        val pushUp = lift(20, "Push-Up", "Chest", "Bodyweight", true)
        val bike = lift(21, "Bike", "Cardio", "Machine", false, tracking = TrackingType.CARDIO)
        val related = listOf(RelatedLift("Dumbbell Curl", 50.0))
        assertNull(suggestStartingWeight(pushUp, related, 8, 1.5f, 1.25f))
        assertNull(suggestStartingWeight(bike, related, 8, 1.5f, 1.25f))
    }

    // ---- weightForReps is the inverse of estimatedOneRepMax ----

    @Test fun weightForReps_isTheInverseOfEstimatedOneRepMax() {
        for (reps in listOf(2, 5, 8, 12, 15)) {
            val e1rm = estimatedOneRepMax(60f, reps)!!
            assertEquals(60.0, weightForReps(e1rm, reps.toDouble()), 1e-9)
        }
        assertEquals(100.0, weightForReps(100.0, 1.0), 0.0)
    }

    // ---- equipmentClassOf / weightStepFor share one decision ----

    @Test fun equipmentClassOf_usesRequiredEquipment_notTheLabel() {
        assertEquals(EquipmentClass.BARBELL, equipmentClassOf(lift(1, "A", type = "Dumbbell", equipment = arrayOf(Equipment.BARBELL, Equipment.DUMBBELLS))))
        assertEquals(EquipmentClass.DUMBBELLS, equipmentClassOf(lift(2, "B", type = "Machine", equipment = arrayOf(Equipment.DUMBBELLS))))
        assertEquals(EquipmentClass.CABLE_OR_MACHINE, equipmentClassOf(lift(3, "C", type = "Barbell", equipment = arrayOf(Equipment.CABLE_STATION))))
        assertEquals(EquipmentClass.CABLE_OR_MACHINE, equipmentClassOf(lift(4, "D", equipment = arrayOf(Equipment.MACHINES))))
        assertEquals(EquipmentClass.OTHER, equipmentClassOf(lift(5, "E", equipment = arrayOf(Equipment.KETTLEBELL))))
        assertEquals(EquipmentClass.OTHER, equipmentClassOf(lift(6, "F", equipment = emptyArray())))
        val settings = AppSettings(dumbbellStepKg = 2f, machineStepKg = 5f)
        assertEquals(2f, weightStepFor(lift(2, "B", equipment = arrayOf(Equipment.DUMBBELLS)), settings), 0f)
    }

    // ---- relatedLifts ----

    private fun workout(id: Long, daysAgo: Long, vararg exercises: CompletedExercise, imported: Boolean = false): CompletedWorkout {
        val end = now.minus(daysAgo, ChronoUnit.DAYS)
        return CompletedWorkout(id, "Arms", end.minusSeconds(3600), end, 60, exercises.toList(), isImported = imported)
    }

    private fun done(ex: MasterExercise, kg: Float, reps: Int) =
        CompletedExercise(ex.id, ex.name, ex.equipmentType.equals("Bodyweight", true), listOf(LoggedSet(1, kg, reps, 2f)), ex.isCardio)

    @Test fun relatedLifts_sameMuscleEquipmentClassAndCompound_bestE1rmInTheWindow() {
        val library = listOf(
            curl, hammer,
            lift(3, "Cable Curl", equipment = arrayOf(Equipment.CABLE_STATION)),          // other equipment class
            lift(4, "Bench", "Chest", "Dumbbell", true, Equipment.DUMBBELLS),              // other muscle group
            lift(5, "Chin-Up", "Biceps", "Dumbbell", true, Equipment.DUMBBELLS)            // compound differs
        )
        val workouts = listOf(
            workout(1, 10, done(curl, 40f, 10), done(library[2], 20f, 10), done(library[3], 50f, 8)),
            workout(2, 5, done(curl, 30f, 1)), // lower than the 53.3 above
            workout(3, 3, done(library[4], 60f, 5))
        )
        val related = relatedLifts(hammer, library, workouts, now)
        assertEquals(listOf("Dumbbell Curl"), related.map { it.name })
        assertEquals(estimatedOneRepMax(40f, 10)!!, related.single().bestE1rm, 1e-9)
    }

    @Test fun relatedLifts_olderThan90Days_andTheTargetItself_areIgnored() {
        val library = listOf(curl, hammer)
        assertEquals(emptyList<RelatedLift>(), relatedLifts(hammer, library, listOf(workout(1, 91, done(curl, 40f, 10))), now))
        assertNotNull(relatedLifts(hammer, library, listOf(workout(1, 89, done(curl, 40f, 10))), now).singleOrNull())
        assertEquals(emptyList<RelatedLift>(), relatedLifts(hammer, library, listOf(workout(1, 5, done(hammer, 40f, 10))), now))
    }

    @Test fun relatedLifts_importedSessionsCount_cardioAndBodyweightDoNot() {
        val chinUp = lift(7, "Pull-Up", "Biceps", "Bodyweight", false, equipment = emptyArray())
        val library = listOf(curl, hammer, chinUp)
        val workouts = listOf(
            workout(1, 20, done(curl, 40f, 10), imported = true),
            workout(2, 5, done(chinUp, 0f, 12))
        )
        assertEquals(listOf("Dumbbell Curl"), relatedLifts(hammer, library, workouts, now).map { it.name })
    }
}
