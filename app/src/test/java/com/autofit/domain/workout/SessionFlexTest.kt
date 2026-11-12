package com.autofit.domain.workout

import com.autofit.domain.model.CardioEffort
import com.autofit.domain.model.CardioResult
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import com.autofit.domain.model.TrackingType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionFlexTest {

    private val bench = RoutineExercise("Barbell Bench Press", 4, 6, 10, 2f)
    private val fly = RoutineExercise("Cable Fly", 3, 10, 15, 1f)
    private val press = RoutineExercise("Overhead Press", 3, 8, 12, 2f)
    private val bike = RoutineExercise("Stationary Bike", 1, 0, 0, 0f, TrackingType.CARDIO, 20, CardioEffort.EASY)
    private val walk = RoutineExercise("Walking", 1, 0, 0, 0f, TrackingType.CARDIO, 30, CardioEffort.EASY)
    private val legs = RoutineExercise("Barbell Squat", 4, 5, 8, 2f)

    private val snapshot = listOf(bench, fly, press)

    private fun entry(id: Long, name: String, template: String? = name) = SessionEntry(id, name, template)
    private val same = listOf(entry(1, bench.exerciseName), entry(2, fly.exerciseName), entry(3, press.exerciseName))

    private fun routine(vararg days: RoutineDay) = GeneratedRoutine("My routine", days.toList())
    private val push = RoutineDay("Push", snapshot)
    private val pull = RoutineDay("Pull", listOf(legs))

    private val curl = MasterExercise(9, "Dumbbell Curl", "Arms", "Dumbbell", false, emptySet())
    private val cardioMaster = MasterExercise(10, "Stationary Bike", "Cardio", "Cardio", false, emptySet(), trackingType = TrackingType.CARDIO)

    // ------------------------------------------------------------------ diff

    @Test fun noChange_isEmpty() = assertTrue(templateDiff(snapshot, same).isEmpty())

    @Test fun removed() {
        assertEquals(listOf(TemplateChange.Removed("Cable Fly")), templateDiff(snapshot, same.filter { it.exerciseId != 2L }))
    }

    @Test fun added() {
        assertEquals(listOf(TemplateChange.Added("Dumbbell Curl")), templateDiff(snapshot, same + entry(9, "Dumbbell Curl", null)))
    }

    @Test fun swapped_keepsTheOriginalAsTheFrom() {
        val entries = listOf(entry(1, "Barbell Bench Press"), entry(7, "Pec Deck", "Cable Fly"), entry(3, "Overhead Press"))
        assertEquals(listOf(TemplateChange.Swapped("Cable Fly", "Pec Deck")), templateDiff(snapshot, entries))
    }

    @Test fun swappedTwice_isOneSwapFromTheTemplate() {
        // The ViewModel hands the template name on, so X -> Y -> Z reads as X -> Z.
        val entries = listOf(entry(1, "Barbell Bench Press"), entry(8, "Machine Fly", "Cable Fly"), entry(3, "Overhead Press"))
        assertEquals(listOf(TemplateChange.Swapped("Cable Fly", "Machine Fly")), templateDiff(snapshot, entries))
    }

    @Test fun addedThenSwapped_isStillJustAdded() {
        val entries = same + entry(11, "Hammer Curl", null)
        assertEquals(listOf(TemplateChange.Added("Hammer Curl")), templateDiff(snapshot, entries))
    }

    @Test fun mixed_removedThenSwappedThenAdded() {
        val entries = listOf(entry(7, "Seated Row", "Barbell Bench Press"), entry(3, "Overhead Press"), entry(9, "Dumbbell Curl", null))
        assertEquals(
            listOf(
                TemplateChange.Removed("Cable Fly"),
                TemplateChange.Swapped("Barbell Bench Press", "Seated Row"),
                TemplateChange.Added("Dumbbell Curl")
            ),
            templateDiff(snapshot, entries)
        )
    }

    @Test fun reorderOnly_isNoChange() = assertTrue(templateDiff(snapshot, same.reversed()).isEmpty())

    @Test fun setCountOnly_isNoChange() {
        // Entries carry no set data at all: set edits cannot show up.
        assertTrue(templateDiff(snapshot.map { it.copy(sets = 9) }.take(3), same).isEmpty())
    }

    @Test fun removedThenAddedBackByName_isNoChange() {
        val entries = listOf(entry(1, "Barbell Bench Press"), entry(3, "Overhead Press"), entry(2, "Cable Fly", null))
        assertTrue(templateDiff(snapshot, entries).isEmpty())
    }

    @Test fun cardioItemAddedAndRemoved() {
        val withCardio = snapshot + bike
        val cardioEntries = same + entry(20, "Stationary Bike")
        assertTrue(templateDiff(withCardio, cardioEntries).isEmpty())
        assertEquals(listOf(TemplateChange.Removed("Stationary Bike")), templateDiff(withCardio, same))
        assertEquals(listOf(TemplateChange.Added("Walking")), templateDiff(withCardio, cardioEntries + entry(21, "Walking", null)))
    }

    @Test fun changeText_readsLikeTheCard() {
        assertEquals("Removed: Cable Fly", TemplateChange.Removed("Cable Fly").text())
        assertEquals("Added: Dumbbell Curl", TemplateChange.Added("Dumbbell Curl").text())
        assertEquals("Swapped: Barbell Row -> Seated Row", TemplateChange.Swapped("Barbell Row", "Seated Row").text())
    }

    // ------------------------------------------------------------------ apply

    private fun ready(r: TemplateUpdate) = (r as TemplateUpdate.Ready).routine

    @Test fun removed_isDroppedFromThatDayOnly() {
        val r = routine(push, pull)
        val out = ready(applyTemplateUpdate(r, "Push", listOf(TemplateChange.Removed("Cable Fly")), emptyMap()))
        assertEquals(listOf(bench, press), out.days[0].exercises)
        assertEquals(pull, out.days[1]) // untouched
        assertEquals(r.routineName, out.routineName)
    }

    @Test fun swapped_takesTheOldPositionSetsRepRangeAndRir() {
        val out = ready(applyTemplateUpdate(routine(push), "Push", listOf(TemplateChange.Swapped("Cable Fly", "Pec Deck")), emptyMap()))
        val item = out.days[0].exercises[1]
        assertEquals(RoutineExercise("Pec Deck", 3, 10, 15, 1f), item) // same slot, same numbers; routines hold no weight
    }

    @Test fun addedStrength_usesTickedSets_clamped_andEditorDefaults() {
        fun added(ticked: Int) = ready(
            applyTemplateUpdate(routine(push), "Push", listOf(TemplateChange.Added("Dumbbell Curl")), mapOf("dumbbell curl" to AddedInfo(curl, ticked, null)))
        ).days[0].exercises.last()

        assertEquals(4, added(4).sets)
        assertEquals(5, added(9).sets) // clamped to 5
        assertEquals(1, added(1).sets)
        assertEquals(2, added(0).sets) // none ticked: 2
        val item = added(3)
        assertEquals(10, item.repRangeLow) // the editor's default for an isolation lift
        assertEquals(15, item.repRangeHigh)
        assertEquals(1.0f, item.targetRir, 0f)
        assertEquals(TrackingType.STRENGTH, item.kind)
    }

    @Test fun addedCardio_usesLoggedMinutesClamped_andEffortOrEasy() {
        fun added(cardio: CardioResult?) = ready(
            applyTemplateUpdate(routine(push), "Push", listOf(TemplateChange.Added("Stationary Bike")), mapOf("stationary bike" to AddedInfo(cardioMaster, 0, cardio)))
        ).days[0].exercises.last()

        val normal = added(CardioResult(25 * 60, null, CardioEffort.MODERATE))
        assertEquals(25, normal.minutes)
        assertEquals(CardioEffort.MODERATE, normal.effort)
        assertEquals(60, added(CardioResult(90 * 60)).minutes)
        assertEquals(5, added(CardioResult(60)).minutes)
        assertEquals(CardioEffort.EASY, added(CardioResult(25 * 60, null, null)).effort)
        assertEquals(20, added(null).minutes) // nothing logged: the editor default
        assertTrue(normal.isCardio)
    }

    @Test fun apply_isBlockedWhenNoStrengthWouldRemain() {
        val day = RoutineDay("Push", listOf(bench, bike))
        val result = applyTemplateUpdate(routine(day), "Push", listOf(TemplateChange.Removed("Barbell Bench Press")), emptyMap())
        assertEquals(TemplateUpdate.Blocked("A day needs at least one strength exercise."), result)
    }

    @Test fun apply_isBlockedByASecondCardioItem() {
        val day = RoutineDay("Push", listOf(bench, bike))
        val result = applyTemplateUpdate(
            routine(day), "Push", listOf(TemplateChange.Added("Walking")),
            mapOf("walking" to AddedInfo(MasterExercise(11, "Walking", "Cardio", "Cardio", false, emptySet(), trackingType = TrackingType.CARDIO), 0, CardioResult(1200)))
        )
        assertTrue(result is TemplateUpdate.Blocked)
        assertTrue((result as TemplateUpdate.Blocked).reason.isNotBlank())
    }

    @Test fun apply_isBlockedWhenTheDayWouldBeEmpty() {
        val result = applyTemplateUpdate(routine(RoutineDay("Pull", listOf(legs))), "Pull", listOf(TemplateChange.Removed("Barbell Squat")), emptyMap())
        assertTrue(result is TemplateUpdate.Blocked)
    }

    @Test fun apply_ignoresProblemsOfOtherDays() {
        // The other day is already empty (not this session's business): updating Push must still work.
        val r = routine(push, RoutineDay("Empty", emptyList()))
        assertTrue(applyTemplateUpdate(r, "Push", listOf(TemplateChange.Removed("Cable Fly")), emptyMap()) is TemplateUpdate.Ready)
    }

    @Test fun apply_withAMissingDay_isBlocked() {
        assertTrue(applyTemplateUpdate(routine(push), "Gone", listOf(TemplateChange.Removed("Cable Fly")), emptyMap()) is TemplateUpdate.Blocked)
    }

    // ------------------------------------------------------------------ card decision

    private fun state(routineId: Long? = 1L, entries: List<SessionEntry> = same.filter { it.exerciseId != 2L }, snap: List<RoutineExercise> = snapshot) =
        SessionFlexState(1, routineId, "Push", snap, entries)

    @Test fun card_isShownForAnExerciseLevelChange() {
        val d = decideFlexCard(state(), routine(push), emptyMap())
        assertTrue(d is FlexCardDecision.Show)
        assertEquals(listOf(TemplateChange.Removed("Cable Fly")), (d as FlexCardDecision.Show).changes)
    }

    @Test fun card_hiddenForAQuickWorkout() = assertEquals(FlexCardDecision.Hidden, decideFlexCard(state(routineId = null, snap = emptyList()), routine(push), emptyMap()))

    @Test fun card_hiddenWhenThereIsNoChange() = assertEquals(FlexCardDecision.Hidden, decideFlexCard(state(entries = same), routine(push), emptyMap()))

    @Test fun card_hiddenWhenTheRoutineIsGone() = assertEquals(FlexCardDecision.Hidden, decideFlexCard(state(), null, emptyMap()))

    @Test fun card_hiddenWhenTheDayIsGone() = assertEquals(FlexCardDecision.Hidden, decideFlexCard(state(), routine(pull), emptyMap()))

    @Test fun card_hiddenWhenTheRoutineWasEditedAfterTheSessionStarted() {
        val edited = RoutineDay("Push", listOf(bench, fly.copy(sets = 4), press))
        assertEquals(FlexCardDecision.Hidden, decideFlexCard(state(), routine(edited), emptyMap()))
    }

    @Test fun card_hiddenWithNoStoredState() = assertEquals(FlexCardDecision.Hidden, decideFlexCard(null, routine(push), emptyMap()))
}
